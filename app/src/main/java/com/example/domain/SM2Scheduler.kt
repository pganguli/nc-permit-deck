package com.example.domain

import com.example.data.local.CardProgressEntity
import com.example.model.AnkiRating
import kotlin.math.max
import kotlin.math.roundToInt

object SM2Scheduler {
  private const val MILLIS_PER_DAY = 86_400_000L

  fun schedule(
    current: CardProgressEntity?,
    questionId: String,
    rating: AnkiRating,
    nowMillis: Long,
  ): CardProgressEntity {
    val prev = current ?: CardProgressEntity(questionId = questionId)
    val q = rating.quality

    var repetitions = prev.repetitions
    var easeFactor = prev.easeFactor
    var intervalDays = prev.intervalDays
    var lapses = prev.lapses
    var totalCorrect = prev.totalCorrect
    var totalIncorrect = prev.totalIncorrect

    when (rating) {
      AnkiRating.AGAIN -> {
        repetitions = 0
        intervalDays = 0.0
        lapses += 1
        totalIncorrect += 1
        easeFactor = max(1.3, easeFactor - 0.2)
        val dueAt = nowMillis
        return prev.copy(
          repetitions = repetitions,
          intervalDays = intervalDays,
          easeFactor = easeFactor,
          dueTimestamp = dueAt,
          lapses = lapses,
          totalIncorrect = totalIncorrect,
          lastReviewedAt = nowMillis,
        )
      }
      AnkiRating.HARD -> {
        totalCorrect += 1
        intervalDays =
          when (repetitions) {
            0 -> 0.5 // 12 hours
            1 -> 2.0
            else -> max(1.0, intervalDays * 1.2)
          }
        repetitions += 1
        easeFactor = max(1.3, easeFactor - 0.15)
      }
      AnkiRating.GOOD -> {
        totalCorrect += 1
        intervalDays =
          when (repetitions) {
            0 -> 1.0
            1 -> 6.0
            else -> max(1.0, (intervalDays * easeFactor).roundToInt().toDouble())
          }
        repetitions += 1
      }
      AnkiRating.EASY -> {
        totalCorrect += 1
        intervalDays =
          when (repetitions) {
            0 -> 4.0
            1 -> 8.0
            else -> max(2.0, (intervalDays * easeFactor * 1.3).roundToInt().toDouble())
          }
        repetitions += 1
        easeFactor = max(1.3, easeFactor + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)))
      }
    }

    val dueAt = nowMillis + (intervalDays * MILLIS_PER_DAY).toLong()
    return prev.copy(
      repetitions = repetitions,
      intervalDays = intervalDays,
      easeFactor = easeFactor,
      dueTimestamp = dueAt,
      lapses = lapses,
      totalCorrect = totalCorrect,
      totalIncorrect = totalIncorrect,
      lastReviewedAt = nowMillis,
    )
  }

  fun previewIntervalLabel(current: CardProgressEntity?, rating: AnkiRating): String {
    val simulated =
      schedule(current = current, questionId = current?.questionId ?: "", rating = rating, nowMillis = 0L)
    val days = simulated.intervalDays
    return when {
      rating == AnkiRating.AGAIN -> "<1m"
      days < 1.0 -> "${(days * 24).roundToInt().coerceAtLeast(1)}h"
      days < 30.0 -> "${days.roundToInt()}d"
      else -> "${(days / 30.0).roundToInt()}mo"
    }
  }
}
