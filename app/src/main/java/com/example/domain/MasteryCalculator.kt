package com.example.domain

import com.example.data.local.CardProgressEntity
import com.example.data.local.QuestionWithProgress
import com.example.model.CategoryMastery
import com.example.model.HandbookCategory
import kotlin.math.roundToInt

object MasteryCalculator {
  private const val WEAK_MASTERY_PCT = 50
  private const val WEAK_UNREMEDIATED_LAPSES = 2
  /** Don't judge a topic on one or two data points, in either direction. */
  private const val MIN_EVIDENCE = 3

  /**
   * Returns one [CategoryMastery] per category, in the given order. Exam accuracy below
   * [passPercent] (the bank's practice pass mark) flags a topic.
   */
  fun compute(
    items: List<QuestionWithProgress>,
    categories: List<HandbookCategory>,
    passPercent: Int,
    nowMillis: Long,
  ): List<CategoryMastery> {
    val grouped = items.groupBy { it.question.category }
    return categories.map { category ->
      val progress = grouped[category.id].orEmpty().map { it.progress }
      val total = progress.size
      val reviewed = progress.count { it.isReviewed }
      // Accuracy is objective: exam/drill answers only, never flashcard self-ratings.
      val examCorrect = progress.sumOf { it?.examCorrect ?: 0 }
      val examIncorrect = progress.sumOf { it?.examIncorrect ?: 0 }
      val attempts = examCorrect + examIncorrect
      val accuracyPct = if (attempts > 0) (examCorrect * 100.0 / attempts).roundToInt() else null

      val weighted = progress.sumOf { masteryWeight(it) }
      val masteryPct = percentOf(weighted, total)
      // Weakness is judged only on cards the learner has actually seen, so studying one card
      // correctly in a fresh topic doesn't immediately flag the whole topic as "needs focus".
      val reviewedMasteryPct = percentOf(weighted, reviewed)
      val unremediatedLapses = progress.count { it != null && it.lapses > 0 && it.repetitions < 2 }

      CategoryMastery(
        category = category,
        totalCards = total,
        reviewedCards = reviewed,
        masteredCards = progress.count { it.isMastered },
        dueCards = progress.count { it.isReviewDue(nowMillis) },
        newCards = progress.count { it.isNew },
        examCorrect = examCorrect,
        examIncorrect = examIncorrect,
        masteryPct = masteryPct,
        accuracyPct = accuracyPct,
        needsAttention =
          (attempts >= MIN_EVIDENCE && accuracyPct != null && accuracyPct < passPercent) ||
            (reviewed >= MIN_EVIDENCE && reviewedMasteryPct < WEAK_MASTERY_PCT) ||
            unremediatedLapses >= WEAK_UNREMEDIATED_LAPSES,
      )
    }
  }

  private fun masteryWeight(p: CardProgressEntity?): Double {
    if (p == null || !p.isReviewed) return 0.0
    return when {
      p.isMastered -> 1.0
      p.totalCorrect > p.totalIncorrect -> 0.6
      else -> 0.2
    }
  }

  private fun percentOf(weighted: Double, count: Int): Int =
    if (count == 0) 0 else (weighted / count * 100.0).roundToInt().coerceIn(0, 100)
}
