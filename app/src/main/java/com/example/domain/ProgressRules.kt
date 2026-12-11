package com.example.domain

import com.example.data.local.CardProgressEntity
import java.util.Calendar
import java.util.TimeZone

/** Practice pass mark used by the app (20 of 25). Not a figure published in the handbook. */
const val PASSING_SCORE_PERCENT = 80

/** How many never-studied flashcards are introduced per day, so day one isn't an 84-card wall. */
const val NEW_CARDS_PER_DAY = 20

/** Uses integer cross-multiplication so 20/25 is exactly a pass with no floating-point drift. */
fun isPassingScore(correct: Int, total: Int): Boolean =
  total > 0 && correct * 100 >= total * PASSING_SCORE_PERCENT

fun scorePercent(correct: Int, total: Int): Int = if (total > 0) correct * 100 / total else 0

/** A card with no progress row has never been studied and is therefore due. */
fun CardProgressEntity?.isDue(nowMillis: Long): Boolean = this == null || dueTimestamp <= nowMillis

/** Never studied as a flashcard (it may still have been seen in an exam). */
val CardProgressEntity?.isNew: Boolean
  get() = this == null || firstReviewedAt == 0L

/** A studied flashcard that is due again. */
fun CardProgressEntity?.isReviewDue(nowMillis: Long): Boolean = !isNew && isDue(nowMillis)

/** Missed in an exam but never studied as a flashcard — surfaces ahead of the new-card limit. */
val CardProgressEntity?.isExamMissedNew: Boolean
  get() = this != null && isNew && lapses > 0

val CardProgressEntity?.isReviewed: Boolean
  get() = this != null && lastReviewedAt > 0L

val CardProgressEntity?.isMastered: Boolean
  get() = this != null && repetitions >= 2 && intervalDays >= 3.0 && totalIncorrect <= totalCorrect

fun startOfLocalDay(nowMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long =
  Calendar.getInstance(timeZone)
    .apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    .timeInMillis

/**
 * New flashcards the learner may still start today, given everything studied so far.
 * [extraToday] is any additional allowance the learner unlocked by choosing to study ahead.
 */
fun newCardsAllowedToday(all: List<CardProgressEntity?>, nowMillis: Long, extraToday: Int = 0): Int {
  val dayStart = startOfLocalDay(nowMillis)
  val introducedToday = all.count { it != null && it.firstReviewedAt >= dayStart }
  return (NEW_CARDS_PER_DAY + extraToday - introducedToday).coerceAtLeast(0)
}
