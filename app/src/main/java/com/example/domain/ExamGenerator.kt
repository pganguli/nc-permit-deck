package com.example.domain

import com.example.data.local.QuestionEntity
import com.example.data.local.QuestionWithProgress
import com.example.model.HandbookCategory

object ExamGenerator {

  /**
   * Builds an official 25-question NC DMV simulation balanced across all 8 handbook categories
   * so no category of questions is ever omitted.
   */
  fun generateOfficial25(allItems: List<QuestionWithProgress>): List<QuestionEntity> {
    if (allItems.isEmpty()) return emptyList()
    val byCategory = allItems.groupBy { it.question.category }
    val selected = mutableListOf<QuestionWithProgress>()

    // 3 questions from each of the 8 categories = 24 questions
    HandbookCategory.entries.forEach { category ->
      val pool = byCategory[category].orEmpty()
      val prioritized =
        pool
          .shuffled()
          .sortedByDescending { item ->
            val p = item.progress
            val incorrectWeight = (p?.totalIncorrect ?: 0) * 3
            val unseenWeight = if (p == null || p.lastReviewedAt == 0L) 2 else 0
            incorrectWeight + unseenWeight
          }
      selected.addAll(prioritized.take(3))
    }

    // 25th question: pick from Traffic Signs or weakest remaining question
    val selectedIds = selected.map { it.question.id }.toSet()
    val remaining =
      allItems
        .filter { it.question.id !in selectedIds }
        .shuffled()
        .sortedByDescending { item ->
          val signBoost = if (item.question.category == HandbookCategory.SIGNS_MARKINGS) 2 else 0
          val missBoost = (item.progress?.totalIncorrect ?: 0) * 3
          signBoost + missBoost
        }

    val needed = (25 - selected.size).coerceAtLeast(0)
    if (needed > 0) {
      selected.addAll(remaining.take(needed))
    }

    return selected.map { it.question }.shuffled()
  }

  /**
   * Builds a focused 10-question drill targeting either a specific handbook category
   * or the learner's weakest categories across past reviews and exams.
   */
  fun generateWeakTopicDrill(
    allItems: List<QuestionWithProgress>,
    targetCategory: HandbookCategory? = null,
    count: Int = 10,
  ): List<QuestionEntity> {
    if (allItems.isEmpty() || count <= 0) return emptyList()

    if (targetCategory != null) {
      return allItems
        .filter { it.question.category == targetCategory }
        .shuffled()
        .sortedByDescending { item ->
          val p = item.progress
          (p?.totalIncorrect ?: 0) * 5 + (p?.lapses ?: 0) * 3 - (p?.repetitions ?: 0)
        }
        .take(count)
        .map { it.question }
    }

    // Rank categories by weakness (highest error rate / lapses, then least mastered)
    val categoryWeakness =
      HandbookCategory.entries.associateWith { cat ->
        val items = allItems.filter { it.question.category == cat }
        val wrong = items.sumOf { it.progress?.totalIncorrect ?: 0 }
        val correct = items.sumOf { it.progress?.totalCorrect ?: 0 }
        val lapses = items.sumOf { it.progress?.lapses ?: 0 }
        val total = wrong + correct
        val errorRate = if (total > 0) wrong.toDouble() / total else 0.35
        errorRate * 100.0 + lapses * 5.0 - items.count { (it.progress?.repetitions ?: 0) >= 2 } * 2.0
      }

    val rankedQuestions =
      allItems
        .shuffled()
        .sortedByDescending { item ->
          val catScore = categoryWeakness[item.question.category] ?: 0.0
          val qMiss = (item.progress?.totalIncorrect ?: 0) * 15.0
          val qLapse = (item.progress?.lapses ?: 0) * 8.0
          catScore + qMiss + qLapse
        }

    return rankedQuestions.take(count).map { it.question }.shuffled()
  }
}
