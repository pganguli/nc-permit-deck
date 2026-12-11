package com.example.data.bank

import com.example.data.local.QuestionEntity
import com.example.model.HandbookCategory
import com.example.model.TrafficSignType
import kotlinx.serialization.Serializable

/**
 * A self-contained question bank for one jurisdiction's knowledge test, loaded from JSON.
 *
 * The format is documented in docs/question-bank.md and described by
 * docs/question-bank.schema.json. Bundled banks live in assets/banks/<id>.json.
 */
@Serializable
data class QuestionBank(
  /** Format of this file; bump when making incompatible changes to the schema. */
  val formatVersion: Int,
  /** Stable, unique id such as "us-nc". Prefixes every question id, so never change it. */
  val id: String,
  /** Display name of the jurisdiction, e.g. "North Carolina". */
  val name: String,
  /** BCP 47 language tag of the content. */
  val language: String,
  /** Content version, bumped whenever questions change. */
  val version: String,
  val source: BankSource,
  val exam: ExamRules,
  val categories: List<HandbookCategory>,
  /** Short reference facts shown in the signs guide. */
  val keyFacts: List<String> = emptyList(),
  /** Sign meanings for this jurisdiction, keyed by [TrafficSignType] name. */
  val signs: Map<String, SignText> = emptyMap(),
  val questions: List<BankQuestion>,
) {
  val categoriesById: Map<String, HandbookCategory> by lazy { categories.associateBy { it.id } }

  fun category(id: String?): HandbookCategory? = id?.let { categoriesById[it] }

  /** Signs this bank describes, in file order, with their jurisdiction-specific wording. */
  val signTexts: List<Pair<TrafficSignType, SignText>> by lazy {
    signs.mapNotNull { (name, text) -> signTypeOrNull(name)?.let { it to text } }
  }

  /** Globally unique id of a question in this bank, as stored in the database. */
  fun storedId(localId: String): String = "$id$ID_SEPARATOR$localId"

  fun toEntities(): List<QuestionEntity> =
    questions.map { q ->
      QuestionEntity(
        id = storedId(q.id),
        bankId = id,
        category = q.category,
        handbookSection = q.source,
        flashcardPrompt = q.flashcard.front,
        flashcardAnswer = q.flashcard.back,
        questionText = q.question,
        optionA = q.options[0],
        optionB = q.options[1],
        optionC = q.options[2],
        optionD = q.options[3],
        correctIndex = q.answer,
        explanation = q.explanation,
        signType = q.sign?.let(::signTypeOrNull),
      )
    }

  /** Structural problems that would break the app, as human-readable messages; empty if valid. */
  fun validate(): List<String> = buildList {
    if (formatVersion != FORMAT_VERSION) add("Unsupported formatVersion $formatVersion")
    if (!ID_PATTERN.matches(id)) add("Bank id \"$id\" must be lowercase letters, digits, and dashes")
    if (categories.isEmpty()) add("No categories")
    if (questions.isEmpty()) add("No questions")

    duplicates(categories.map { it.id }).forEach { add("Duplicate category id \"$it\"") }
    duplicates(questions.map { it.id }).forEach { add("Duplicate question id \"$it\"") }

    with(exam) {
      if (questionCount <= 0) add("exam.questionCount must be positive")
      if (passPercent !in 1..100) add("exam.passPercent must be 1–100")
      if (timeLimitMinutes <= 0) add("exam.timeLimitMinutes must be positive")
      signsTest?.let {
        if (it.category !in categoriesById) add("exam.signsTest.category \"${it.category}\" is not a category")
        if (signTexts.size < 4) add("The signs test needs at least 4 signs")
      }
    }
    signs.keys.filter { signTypeOrNull(it) == null }.forEach { add("Unknown sign \"$it\"") }

    val used = questions.map { it.category }.toSet()
    categories.filter { it.id !in used }.forEach { add("Category \"${it.id}\" has no questions") }

    questions.forEach { q ->
      val at = "Question \"${q.id}\""
      if (!QUESTION_ID_PATTERN.matches(q.id)) add("$at: id must be letters, digits, '_' or '-'")
      if (q.category !in categoriesById) add("$at: unknown category \"${q.category}\"")
      if (q.options.size != OPTION_COUNT) add("$at: needs exactly $OPTION_COUNT options")
      if (q.answer !in q.options.indices) add("$at: answer index ${q.answer} out of range")
      if (q.options.map { it.trim().lowercase() }.toSet().size != q.options.size) {
        add("$at: options must be distinct")
      }
      val blank =
        listOf(q.source, q.flashcard.front, q.flashcard.back, q.question, q.explanation) + q.options
      if (blank.any { it.isBlank() }) add("$at: has an empty field")
      if (q.sign != null && signTypeOrNull(q.sign) == null) add("$at: unknown sign \"${q.sign}\"")
    }
  }

  companion object {
    const val FORMAT_VERSION = 1
    const val OPTION_COUNT = 4
    const val ID_SEPARATOR = "/"
    private val ID_PATTERN = Regex("[a-z0-9]+(-[a-z0-9]+)*")
    private val QUESTION_ID_PATTERN = Regex("[A-Za-z0-9_-]+")

    private fun signTypeOrNull(name: String): TrafficSignType? =
      TrafficSignType.entries.firstOrNull { it.name == name }

    private fun duplicates(ids: List<String>): Set<String> =
      ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
  }
}

@Serializable
data class BankSource(
  val title: String,
  val publisher: String,
  val edition: String? = null,
  val url: String? = null,
)

@Serializable
data class ExamRules(
  /** Questions in a full practice knowledge test. */
  val questionCount: Int,
  /** Practice pass mark used by the app. */
  val passPercent: Int,
  val timeLimitMinutes: Int,
  /** Present if the jurisdiction tests sign recognition; enables the practice signs test. */
  val signsTest: SignsTestRules? = null,
)

@Serializable
data class SignsTestRules(
  /** Category that sign-test results and sign questions belong to. */
  val category: String,
  /** Handbook citation shown with sign-test answers. */
  val source: String,
)

@Serializable data class SignText(val meaning: String, val shortMeaning: String)

@Serializable data class Flashcard(val front: String, val back: String)

@Serializable
data class BankQuestion(
  /** Unique within the bank. Progress is keyed by it, so never reuse or renumber ids. */
  val id: String,
  val category: String,
  /** Handbook citation, including page numbers. */
  val source: String,
  val flashcard: Flashcard,
  val question: String,
  val options: List<String>,
  /** Zero-based index into [options]. Options are shuffled when shown. */
  val answer: Int,
  val explanation: String,
  /** Optional [TrafficSignType] name to draw alongside the question. */
  val sign: String? = null,
)
