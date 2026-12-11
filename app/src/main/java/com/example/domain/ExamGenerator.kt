package com.example.domain

import com.example.data.bank.QuestionBank
import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionWithProgress
import com.example.model.TrafficSignType
import kotlin.math.ceil
import kotlin.random.Random

object ExamGenerator {
  const val DRILL_SIZE = 10
  /** An untargeted weak-topic drill never takes more than this share from a single topic. */
  private const val MAX_DRILL_SHARE_PER_CATEGORY = 0.6
  /** Questions answered correctly this recently are pushed to the back of drills. */
  private const val RECENT_WINDOW_MILLIS = 12 * 60 * 60 * 1000L
  const val SIGN_QUESTION_ID_PREFIX = "signtest_"

  /**
   * Builds a full practice knowledge test (the bank's question count) balanced across all of the
   * bank's categories, so none is ever omitted. Options are shuffled so answer position can't be
   * memorized.
   */
  fun generateOfficial25(
    allItems: List<QuestionWithProgress>,
    bank: QuestionBank,
    random: Random = Random.Default,
  ): List<QuestionEntity> {
    if (allItems.isEmpty()) return emptyList()
    val examSize = bank.exam.questionCount
    val perCategory = (examSize / bank.categories.size).coerceAtLeast(1)
    val signsCategory = bank.exam.signsTest?.category
    val byCategory = allItems.groupBy { it.question.category }
    val selected = mutableListOf<QuestionWithProgress>()

    // An even share from each category (3 each for 25 questions over 8 topics)...
    bank.categories.forEach { category ->
      val prioritized =
        byCategory[category.id].orEmpty().shuffled(random).sortedByDescending { item ->
          val p = item.progress
          (p?.totalIncorrect ?: 0) * 3 + if (p.isReviewed) 0 else 2
        }
      selected.addAll(prioritized.take(perCategory))
    }

    // ...then fill the remainder favouring signs and previously missed questions.
    val selectedIds = selected.map { it.question.id }.toSet()
    val remaining =
      allItems
        .filter { it.question.id !in selectedIds }
        .shuffled(random)
        .sortedByDescending { item ->
          val signBoost = if (item.question.category == signsCategory) 2 else 0
          signBoost + (item.progress?.totalIncorrect ?: 0) * 3
        }
    selected.addAll(remaining.take((examSize - selected.size).coerceAtLeast(0)))

    return selected.take(examSize).map { it.question.withShuffledOptions(random) }.shuffled(random)
  }

  /**
   * Builds a focused drill targeting either one category (by id) or the learner's weakest topics.
   * Untargeted drills mix topics (no single topic above 60%), and questions the learner just got
   * right are deprioritized so repeated drills don't keep serving the same handful of items.
   */
  fun generateWeakTopicDrill(
    allItems: List<QuestionWithProgress>,
    targetCategory: String? = null,
    count: Int = DRILL_SIZE,
    nowMillis: Long = System.currentTimeMillis(),
    random: Random = Random.Default,
  ): List<QuestionEntity> {
    if (allItems.isEmpty() || count <= 0) return emptyList()

    fun recentPenalty(item: QuestionWithProgress): Double {
      val p = item.progress ?: return 0.0
      val recentlyRight =
        p.lastReviewedAt > nowMillis - RECENT_WINDOW_MILLIS && p.totalCorrect > p.totalIncorrect
      return if (recentlyRight) 50.0 else 0.0
    }

    if (targetCategory != null) {
      return allItems
        .filter { it.question.category == targetCategory }
        .shuffled(random)
        .sortedByDescending { item ->
          val p = item.progress
          (p?.totalIncorrect ?: 0) * 5.0 + (p?.lapses ?: 0) * 3.0 - (p?.repetitions ?: 0) -
            recentPenalty(item)
        }
        .take(count)
        .map { it.question.withShuffledOptions(random) }
    }

    // Rank categories by weakness (highest error rate / lapses, then least mastered)
    val byCategory = allItems.groupBy { it.question.category }
    val categoryWeakness =
      byCategory.mapValues { (_, items) ->
        val wrong = items.sumOf { it.progress?.totalIncorrect ?: 0 }
        val correct = items.sumOf { it.progress?.totalCorrect ?: 0 }
        val lapses = items.sumOf { it.progress?.lapses ?: 0 }
        val total = wrong + correct
        val errorRate = if (total > 0) wrong.toDouble() / total else 0.35
        errorRate * 100.0 + lapses * 5.0 - items.count { (it.progress?.repetitions ?: 0) >= 2 } * 2.0
      }

    val ranked =
      allItems.shuffled(random).sortedByDescending { item ->
        val catScore = categoryWeakness[item.question.category] ?: 0.0
        val qMiss = (item.progress?.totalIncorrect ?: 0) * 15.0
        val qLapse = (item.progress?.lapses ?: 0) * 8.0
        catScore + qMiss + qLapse - recentPenalty(item)
      }

    val perCategoryCap = ceil(count * MAX_DRILL_SHARE_PER_CATEGORY).toInt().coerceAtLeast(1)
    val taken = mutableMapOf<String, Int>()
    val picked = mutableListOf<QuestionEntity>()
    for (item in ranked) {
      if (picked.size == count) break
      val cat = item.question.category
      if ((taken[cat] ?: 0) >= perCategoryCap) continue
      taken[cat] = (taken[cat] ?: 0) + 1
      picked += item.question
    }
    // Small banks: top up ignoring the cap rather than returning a short drill.
    if (picked.size < count) {
      val ids = picked.map { it.id }.toSet()
      picked += ranked.map { it.question }.filter { it.id !in ids }.take(count - picked.size)
    }
    return picked.map { it.withShuffledOptions(random) }.shuffled(random)
  }

  /**
   * Practice signs test: one question per sign in the bank, shown as a graphic with no wording,
   * asking what it means. Distractors are other signs' meanings, never both railroad signs in one
   * question, since their meanings overlap. These questions are synthetic and are not tracked as flashcards.
   * Empty if the bank has no signs test.
   */
  fun generateSignsTest(bank: QuestionBank, random: Random = Random.Default): List<QuestionEntity> {
    val rules = bank.exam.signsTest ?: return emptyList()
    val signs = bank.signTexts
    if (signs.size < 4) return emptyList()
    val railroad = setOf(TrafficSignType.RAILROAD_CIRCLE, TrafficSignType.RAILROAD_CROSSBUCK)
    return signs.shuffled(random).map { entry ->
      val (sign, text) = entry
      // Never offer both railroad meanings in one question: they overlap.
      val chosen = mutableListOf(entry)
      for (candidate in signs.filter { it.first != sign }.shuffled(random)) {
        if (chosen.size == 4) break
        val clashes = candidate.first in railroad && chosen.any { it.first in railroad }
        if (!clashes) chosen += candidate
      }
      val options = chosen.shuffled(random).map { it.second.shortMeaning }
      QuestionEntity(
        id = SIGN_QUESTION_ID_PREFIX + sign.name,
        bankId = bank.id,
        category = rules.category,
        handbookSection = rules.source,
        flashcardPrompt = "",
        flashcardAnswer = text.shortMeaning,
        questionText = "What does this sign mean?",
        optionA = options[0],
        optionB = options[1],
        optionC = options[2],
        optionD = options[3],
        correctIndex = options.indexOf(text.shortMeaning),
        explanation = "${sign.label}: ${text.meaning}",
        signType = sign,
      )
    }
  }

  fun isSyntheticSignQuestion(questionId: String): Boolean =
    questionId.startsWith(SIGN_QUESTION_ID_PREFIX)
}

/** Returns a copy with A–D in random order and [QuestionEntity.correctIndex] remapped to match. */
fun QuestionEntity.withShuffledOptions(random: Random = Random.Default): QuestionEntity {
  val original = options()
  val order = original.indices.shuffled(random)
  val shuffled = order.map { original[it] }
  return copy(
    optionA = shuffled[0],
    optionB = shuffled[1],
    optionC = shuffled[2],
    optionD = shuffled[3],
    correctIndex = order.indexOf(correctIndex),
  )
}
