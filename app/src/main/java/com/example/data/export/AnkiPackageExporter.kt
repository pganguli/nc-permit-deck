package com.example.data.export

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.data.local.QuestionEntity
import com.example.data.bank.QuestionBank
import com.example.model.HandbookCategory
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * Writes the flashcards as an Anki package (.apkg): a zip containing a legacy (schema 11) Anki
 * collection — the format Anki and AnkiDroid import — and an empty media manifest.
 *
 * Cards are exported as new (unscheduled) Basic notes in one subdeck per handbook topic. Note GUIDs
 * are derived from question ids, so re-importing an updated export updates notes in place instead
 * of creating duplicates.
 */
class AnkiPackageExporter(
  private val bank: QuestionBank,
  private val nowMillis: () -> Long = System::currentTimeMillis,
) {
  private val rootDeckName = rootDeckName(bank)
  private val rootDeckId = rootDeckId(bank)


  fun export(questions: List<QuestionEntity>, outFile: File, workDir: File): File {
    workDir.mkdirs()
    outFile.parentFile?.mkdirs()
    val dbFile = File(workDir, "collection.anki2")
    dbFile.delete()
    File(workDir, "collection.anki2-journal").delete()

    val db =
      SQLiteDatabase.openDatabase(
        dbFile.path,
        null,
        SQLiteDatabase.CREATE_IF_NECESSARY or
          SQLiteDatabase.OPEN_READWRITE or
          SQLiteDatabase.NO_LOCALIZED_COLLATORS,
      )
    try {
      db.beginTransaction()
      SCHEMA.forEach(db::execSQL)
      writeCollection(db)
      writeNotes(db, questions)
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
      db.close()
    }

    ZipOutputStream(outFile.outputStream().buffered()).use { zip ->
      zip.putNextEntry(ZipEntry("collection.anki2"))
      dbFile.inputStream().use { it.copyTo(zip) }
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("media"))
      zip.write("{}".toByteArray())
      zip.closeEntry()
    }
    dbFile.delete()
    return outFile
  }

  private fun writeCollection(db: SQLiteDatabase) {
    val now = nowMillis()
    val nowSec = now / 1000
    val decks = JSONObject().put("1", deckJson(1, "Default", nowSec))
    decks.put(rootDeckId.toString(), deckJson(rootDeckId, rootDeckName, nowSec))
    bank.categories.forEach { cat ->
      decks.put(deckId(bank, cat).toString(), deckJson(deckId(bank, cat), deckName(bank, cat), nowSec))
    }
    val conf =
      JSONObject()
        .put("activeDecks", JSONArray().put(1))
        .put("curDeck", 1)
        .put("newSpread", 0)
        .put("collapseTime", 1200)
        .put("timeLim", 0)
        .put("estTimes", true)
        .put("dueCounts", true)
        .put("curModel", MODEL_ID.toString())
        .put("nextPos", 1)
        .put("sortType", "noteFld")
        .put("sortBackwards", false)
        .put("addToCur", true)

    db.insertOrThrow(
      "col",
      null,
      ContentValues().apply {
        put("id", 1)
        put("crt", nowSec - nowSec % 86_400)
        put("mod", now)
        put("scm", now)
        put("ver", 11)
        put("dty", 0)
        put("usn", 0)
        put("ls", 0)
        put("conf", conf.toString())
        put("models", JSONObject().put(MODEL_ID.toString(), modelJson(nowSec)).toString())
        put("decks", decks.toString())
        put("dconf", JSONObject().put("1", deckConfigJson()).toString())
        put("tags", "{}")
      },
    )
  }

  private fun writeNotes(db: SQLiteDatabase, questions: List<QuestionEntity>) {
    val nowSec = nowMillis() / 1000
    questions.forEachIndexed { index, q ->
      val id = ID_BASE + index
      val front = buildFront(q)
      db.insertOrThrow(
        "notes",
        null,
        ContentValues().apply {
          put("id", id)
          // Question ids already include the bank id, so GUIDs are unique across banks.
          put("guid", "ncpermitdeck-${q.id}")
          put("mid", MODEL_ID)
          put("mod", nowSec)
          put("usn", -1)
          put("tags", " ${bank.id} ${q.category} ${q.id.substringAfter(QuestionBank.ID_SEPARATOR)} ")
          put("flds", front + FIELD_SEPARATOR + buildBack(q))
          put("sfld", stripHtml(front))
          put("csum", checksum(stripHtml(front)))
          put("flags", 0)
          put("data", "")
        },
      )
      db.insertOrThrow(
        "cards",
        null,
        ContentValues().apply {
          put("id", id)
          put("nid", id)
          put("did", bank.category(q.category)?.let { deckId(bank, it) } ?: rootDeckId)
          put("ord", 0)
          put("mod", nowSec)
          put("usn", -1)
          put("type", 0) // new
          put("queue", 0) // new queue
          put("due", index + 1) // new-card position
          put("ivl", 0)
          put("factor", 0)
          put("reps", 0)
          put("lapses", 0)
          put("left", 0)
          put("odue", 0)
          put("odid", 0)
          put("flags", 0)
          put("data", "")
        },
      )
    }
  }

  private fun buildFront(q: QuestionEntity): String = escape(q.flashcardPrompt)

  private fun buildBack(q: QuestionEntity): String =
    "<div class=answer>${escape(q.flashcardAnswer)}</div>" +
      "<div class=explanation>${escape(q.explanation)}</div>" +
      "<div class=source>${escape(bank.source.title)} · ${escape(q.handbookSection)}</div>"

  private fun deckJson(id: Long, name: String, modSec: Long) =
    JSONObject()
      .put("id", id)
      .put("name", name)
      .put("mod", modSec)
      .put("usn", -1)
      .put("lrnToday", JSONArray().put(0).put(0))
      .put("revToday", JSONArray().put(0).put(0))
      .put("newToday", JSONArray().put(0).put(0))
      .put("timeToday", JSONArray().put(0).put(0))
      .put("collapsed", false)
      .put("browserCollapsed", false)
      .put("desc", if (id == rootDeckId) rootDeckDescription() else "")
      .put("dyn", 0)
      .put("conf", 1)
      .put("extendNew", 0)
      .put("extendRev", 0)

  private fun modelJson(modSec: Long): JSONObject {
    fun field(name: String, ord: Int) =
      JSONObject()
        .put("name", name)
        .put("ord", ord)
        .put("sticky", false)
        .put("rtl", false)
        .put("font", "Arial")
        .put("size", 20)
        .put("media", JSONArray())
    val template =
      JSONObject()
        .put("name", "Card 1")
        .put("ord", 0)
        .put("qfmt", "{{Front}}")
        .put("afmt", "{{FrontSide}}<hr id=answer>{{Back}}")
        .put("did", JSONObject.NULL)
        .put("bqfmt", "")
        .put("bafmt", "")
    return JSONObject()
      .put("id", MODEL_ID)
      .put("name", "Permit Deck (Basic)")
      .put("type", 0)
      .put("mod", modSec)
      .put("usn", -1)
      .put("sortf", 0)
      .put("did", rootDeckId)
      .put("tmpls", JSONArray().put(template))
      .put("flds", JSONArray().put(field("Front", 0)).put(field("Back", 1)))
      .put("css", CARD_CSS)
      .put("latexPre", LATEX_PRE)
      .put("latexPost", "\\end{document}")
      .put("latexsvg", false)
      .put("tags", JSONArray())
      .put("vers", JSONArray())
      .put("req", JSONArray().put(JSONArray().put(0).put("any").put(JSONArray().put(0))))
  }

  private fun deckConfigJson() =
    JSONObject()
      .put("id", 1)
      .put("name", "Default")
      .put("mod", 0)
      .put("usn", 0)
      .put("maxTaken", 60)
      .put("autoplay", true)
      .put("timer", 0)
      .put("replayq", true)
      .put("dyn", false)
      .put(
        "new",
        JSONObject()
          .put("delays", JSONArray().put(1).put(10))
          .put("ints", JSONArray().put(1).put(4).put(0))
          .put("initialFactor", 2500)
          .put("order", 1)
          .put("perDay", 20)
          .put("bury", false),
      )
      .put(
        "rev",
        JSONObject()
          .put("perDay", 200)
          .put("ease4", 1.3)
          .put("ivlFct", 1)
          .put("maxIvl", 36_500)
          .put("bury", false)
          .put("hardFactor", 1.2),
      )
      .put(
        "lapse",
        JSONObject()
          .put("delays", JSONArray().put(10))
          .put("mult", 0)
          .put("minInt", 1)
          .put("leechFails", 8)
          .put("leechAction", 1),
      )

  private fun rootDeckDescription(): String {
    val edition = bank.source.edition?.let { " ($it)" }.orEmpty()
    return escape("Flashcards from the Permit Deck app, grounded in the ${bank.source.title}$edition.")
  }

  companion object {
    private const val FIELD_SEPARATOR = "\u001f"
    // Fixed ids keep the deck and note type stable across exports, so re-imports merge cleanly.
    private const val MODEL_ID = 1_733_900_000_001L
    private const val ROOT_DECK_ID_BASE = 1_733_900_000_100L
    private const val ID_BASE = 1_733_900_100_000L
    /** Deck ids reserved per bank: the root deck plus one per category. */
    private const val DECK_ID_BLOCK = 1_000L

    fun rootDeckName(bank: QuestionBank) = "${bank.name} Permit Deck"

    fun deckName(bank: QuestionBank, category: HandbookCategory) =
      "${rootDeckName(bank)}::${category.title}"

    /** Derived from the bank id (String.hashCode is stable), so each bank's decks keep their ids. */
    fun rootDeckId(bank: QuestionBank): Long =
      ROOT_DECK_ID_BASE + Math.floorMod(bank.id.hashCode(), 1_000_000) * DECK_ID_BLOCK

    fun deckId(bank: QuestionBank, category: HandbookCategory): Long =
      rootDeckId(bank) + 1 + bank.categories.indexOf(category)

    private fun escape(s: String) =
      s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun stripHtml(s: String) =
      s.replace(Regex("<[^>]*>"), "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    /** Anki's duplicate-check checksum: first 8 hex digits of SHA-1 of the stripped sort field. */
    private fun checksum(s: String): Long {
      val digest = MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8))
      return digest.take(4).fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) }
    }

    private const val CARD_CSS =
      ".card { font-family: sans-serif; font-size: 20px; text-align: left; color: #0f172a; " +
        "background: #ffffff; line-height: 1.4; }\n" +
        ".nightMode .card, .night_mode .card { color: #f1f5f9; background: #132238; }\n" +
        ".answer { font-weight: 600; margin-bottom: 12px; }\n" +
        ".explanation { font-size: 16px; opacity: 0.85; }\n" +
        ".source { font-size: 13px; opacity: 0.7; margin-top: 12px; }"

    private const val LATEX_PRE =
      "\\documentclass[12pt]{article}\n\\special{papersize=3in,5in}\n\\usepackage[utf8]{inputenc}\n" +
        "\\usepackage{amssymb,amsmath}\n\\pagestyle{empty}\n\\setlength{\\parindent}{0in}\n" +
        "\\begin{document}\n"

    private val SCHEMA =
      listOf(
        """CREATE TABLE col (id integer primary key, crt integer not null, mod integer not null,
          scm integer not null, ver integer not null, dty integer not null, usn integer not null,
          ls integer not null, conf text not null, models text not null, decks text not null,
          dconf text not null, tags text not null)""",
        """CREATE TABLE notes (id integer primary key, guid text not null, mid integer not null,
          mod integer not null, usn integer not null, tags text not null, flds text not null,
          sfld integer not null, csum integer not null, flags integer not null, data text not null)""",
        """CREATE TABLE cards (id integer primary key, nid integer not null, did integer not null,
          ord integer not null, mod integer not null, usn integer not null, type integer not null,
          queue integer not null, due integer not null, ivl integer not null, factor integer not null,
          reps integer not null, lapses integer not null, left integer not null, odue integer not null,
          odid integer not null, flags integer not null, data text not null)""",
        """CREATE TABLE revlog (id integer primary key, cid integer not null, usn integer not null,
          ease integer not null, ivl integer not null, lastIvl integer not null,
          factor integer not null, time integer not null, type integer not null)""",
        "CREATE TABLE graves (usn integer not null, oid integer not null, type integer not null)",
        "CREATE INDEX ix_notes_usn on notes (usn)",
        "CREATE INDEX ix_cards_usn on cards (usn)",
        "CREATE INDEX ix_revlog_usn on revlog (usn)",
        "CREATE INDEX ix_cards_nid on cards (nid)",
        "CREATE INDEX ix_cards_sched on cards (did, queue, due)",
        "CREATE INDEX ix_revlog_cid on revlog (cid)",
        "CREATE INDEX ix_notes_csum on notes (csum)",
      )
  }
}
