package com.example

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.NcHandbookSeedData
import com.example.data.export.AnkiPackageExporter
import com.example.model.HandbookCategory
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class AnkiExportTest {

  @Test
  fun export_writesAValidSchema11CollectionWithOneNotePerFlashcard() {
    val dir = Files.createTempDirectory("apkg").toFile()
    val questions = NcHandbookSeedData.allQuestions
    val apkg =
      AnkiPackageExporter { 1_765_000_000_000L }
        .export(questions, File(dir, "deck.apkg"), File(dir, "work"))

    // Keep a copy for manual/real-Anki verification (app/build/test-artifacts/).
    apkg.copyTo(File("build/test-artifacts/NC Permit Deck.apkg"), overwrite = true)

    val extracted = File(dir, "collection.anki2")
    ZipFile(apkg).use { zip ->
      assertEquals(setOf("collection.anki2", "media"), zip.entries().toList().map { it.name }.toSet())
      assertEquals("{}", zip.getInputStream(zip.getEntry("media")).readBytes().decodeToString())
      zip.getInputStream(zip.getEntry("collection.anki2")).use { input ->
        extracted.outputStream().use { input.copyTo(it) }
      }
    }

    val db = SQLiteDatabase.openDatabase(extracted.path, null, SQLiteDatabase.OPEN_READONLY)
    try {
      db.rawQuery("SELECT ver, decks, models FROM col", null).use { c ->
        assertTrue(c.moveToFirst())
        assertEquals(11, c.getInt(0))
        val deckNames = JSONObject(c.getString(1)).let { j -> j.keys().asSequence().map { j.getJSONObject(it).getString("name") }.toSet() }
        HandbookCategory.entries.forEach { assertTrue(AnkiPackageExporter.deckName(it) in deckNames) }
        assertEquals(1, JSONObject(c.getString(2)).length())
      }
      db.rawQuery("SELECT COUNT(*), COUNT(DISTINCT guid) FROM notes", null).use { c ->
        c.moveToFirst()
        assertEquals(questions.size, c.getInt(0))
        assertEquals(questions.size, c.getInt(1))
      }
      db.rawQuery("SELECT COUNT(*) FROM cards WHERE type = 0 AND queue = 0", null).use { c ->
        c.moveToFirst()
        assertEquals(questions.size, c.getInt(0))
      }
      val first = questions.first()
      db.rawQuery("SELECT flds, tags FROM notes WHERE guid = ?", arrayOf("ncpermitdeck-${first.id}")).use { c ->
        assertTrue(c.moveToFirst())
        val fields = c.getString(0).split('\u001f')
        assertEquals(2, fields.size)
        assertTrue(fields[1].contains(first.flashcardAnswer.take(10)))
        assertTrue(c.getString(1).contains(first.category.name))
      }
      // Each card lives in its topic's subdeck.
      db.rawQuery("SELECT DISTINCT did FROM cards", null).use { c ->
        assertEquals(HandbookCategory.entries.size, c.count)
      }
    } finally {
      db.close()
      dir.deleteRecursively()
    }
  }
}
