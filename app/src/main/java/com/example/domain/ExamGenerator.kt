package com.example.domain

import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionWithProgress
import com.example.model.HandbookCategory
import com.example.model.TrafficSignType
import kotlin.math.ceil
import kotlin.random.Random

object ExamGenerator {
  const val OFFICIAL_EXAM_SIZE = 25
  const val DRILL_SIZE = 10
  private const val PER_CATEGORY_IN_OFFICIAL = 3
  /** An untargeted weak-topic drill never takes more than this share from a single topic. */
  private const val MAX_DRILL_SHARE_PER_CATEGORY = 0.6
  /** Questions answered correctly this recently are pushed to the back of drills. */
  private const val RECENT_WINDOW_MILLIS = 12 * 60 * 60 * 1000L
  const val SIGN_QUESTION_ID_PREFIX = "signtest_"

  /**
   * Builds a 25-question practice knowledge test balanced across all 8 handbook categories, so no
   * category is ever omitted. Options are shuffled so answer position can't be memorized.
   */
  fun generateOfficial25(
    allItems: List<QuestionWithProgress>,
    random: Random = Random.Default,
  ): List<QuestionEntity> {
    if (allItems.isEmpty()) return emptyList()
    val byCategory = allItems.groupBy { it.question.category }
    val selected = mutableListOf<QuestionWithProgress>()

    // 3 questions from each of the 8 categories = 24 questions
    HandbookCategory.entries.forEach { category ->
      val prioritized =
        byCategory[category].orEmpty().shuffled(random).sortedByDescending { item ->
          val p = item.progress
          (p?.totalIncorrect ?: 0) * 3 + if (p.isReviewed) 0 else 2
        }
      selected.addAll(prioritized.take(PER_CATEGORY_IN_OFFICIAL))
    }

    // Fill the remainder (normally just the 25th) favouring signs and previously missed questions
    val selectedIds = selected.map { it.question.id }.toSet()
    val remaining =
      allItems
        .filter { it.question.id !in selectedIds }
        .shuffled(random)
        .sortedByDescending { item ->
          val signBoost = if (item.question.category == HandbookCategory.SIGNS_MARKINGS) 2 else 0
          signBoost + (item.progress?.totalIncorrect ?: 0) * 3
        }
    selected.addAll(remaining.take((OFFICIAL_EXAM_SIZE - selected.size).coerceAtLeast(0)))

    return selected.map { it.question.withShuffledOptions(random) }.shuffled(random)
  }

  /**
   * Builds a focused drill targeting either one handbook category or the learner's weakest topics.
   * Untargeted drills mix topics (no single topic above 60%), and questions the learner just got
   * right are deprioritized so repeated drills don't keep serving the same handful of items.
   */
  fun generateWeakTopicDrill(
    allItems: List<QuestionWithProgress>,
    targetCategory: HandbookCategory? = null,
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
      HandbookCategory.entries.associateWith { cat ->
        val items = byCategory[cat].orEmpty()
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
    val taken = mutableMapOf<HandbookCategory, Int>()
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
   * Practice signs test: one question per handbook sign, shown as a graphic with no wording, asking
   * what it means. Distractors are other signs' meanings (never the other railroad sign, whose
   * meaning overlaps). These questions are synthetic and are not tracked as flashcards.
   */
  fun generateSignsTest(random: Random = Random.Default): List<QuestionEntity> {
    val signs = TrafficSignType.entries
    val railroad = setOf(TrafficSignType.RAILROAD_CIRCLE, TrafficSignType.RAILROAD_CROSSBUCK)
    return signs.shuffled(random).map { sign ->
      val pool =
        signs.filter { it != sign && !(sign in railroad && it in railroad) }.shuffled(random)
      val options = (listOf(sign) + pool.take(3)).shuffled(random)
      QuestionEntity(
        id = SIGN_QUESTION_ID_PREFIX + sign.name,
        category = HandbookCategory.SIGNS_MARKINGS,
        handbookSection = "Ch. 5 — Traffic Signs (pp. 83–87)",
        flashcardPrompt = "",
        flashcardAnswer = sign.shortMeaning,
        questionText = "What does this sign mean?",
        optionA = options[0].shortMeaning,
        optionB = options[1].shortMeaning,
        optionC = options[2].shortMeaning,
        optionD = options[3].shortMeaning,
        correctIndex = options.indexOf(sign),
        explanation = "${sign.label}: ${sign.meaning}",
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
