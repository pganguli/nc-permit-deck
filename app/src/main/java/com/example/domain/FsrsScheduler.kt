package com.example.domain

import com.example.data.local.CardProgressEntity
import com.example.model.AnkiRating
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What the UI shows under a rating button; formatted (and localized) by the UI layer. */
sealed interface IntervalPreview {
  /** The card comes back later in this same session. */
  data object LaterThisSession : IntervalPreview
  data class Hours(val hours: Int) : IntervalPreview
  data class Days(val days: Int) : IntervalPreview
  data class Months(val months: Int) : IntervalPreview
}

/**
 * FSRS-4.5 scheduler (the algorithm Anki uses by default), with its published default weights.
 *
 * Each card has a memory *stability* S (days until recall probability falls to 90%) and a
 * *difficulty* D (1–10). Intervals target [DESIRED_RETENTION]. Because the next stability depends
 * on how likely the card was to be recalled at review time, early reviews (cramming) barely grow
 * the interval and overdue successes grow it a lot — no special-casing needed.
 *
 * Pure and deterministic given `nowMillis`.
 */
object FsrsScheduler {
  const val MILLIS_PER_DAY = 86_400_000L
  const val DESIRED_RETENTION = 0.9
  private const val MAX_INTERVAL_DAYS = 365.0
  private const val DECAY = -0.5
  private const val FACTOR = 19.0 / 81.0 // makes R(S, S) = 0.9

  /** FSRS-4.5 default parameters. */
  private val W =
    doubleArrayOf(
      0.4872, 1.4003, 3.7145, 13.8206, 5.1618, 1.2298, 0.8975, 0.031, 1.6474, 0.1367, 1.0461,
      2.1072, 0.0793, 0.3246, 1.587, 0.2272, 2.8755,
    )

  private val AnkiRating.grade: Int
    get() =
      when (this) {
        AnkiRating.AGAIN -> 1
        AnkiRating.HARD -> 2
        AnkiRating.GOOD -> 3
        AnkiRating.EASY -> 4
      }

  /** Probability of recalling a card [elapsedDays] after review, given stability [s]. */
  fun retrievability(elapsedDays: Double, s: Double): Double =
    (1 + FACTOR * elapsedDays / s).pow(DECAY)

  private fun initialStability(g: Int) = W[g - 1]

  private fun initialDifficulty(g: Int) = (W[4] - (g - 3) * W[5]).coerceIn(1.0, 10.0)

  private fun nextDifficulty(d: Double, g: Int): Double {
    val raw = d - W[6] * (g - 3)
    return (W[7] * initialDifficulty(3) + (1 - W[7]) * raw).coerceIn(1.0, 10.0) // mean reversion
  }

  private fun recallStability(d: Double, s: Double, r: Double, g: Int): Double {
    val hardPenalty = if (g == 2) W[15] else 1.0
    val easyBonus = if (g == 4) W[16] else 1.0
    return s *
      (exp(W[8]) * (11 - d) * s.pow(-W[9]) * (exp(W[10] * (1 - r)) - 1) * hardPenalty * easyBonus + 1)
  }

  private fun forgetStability(d: Double, s: Double, r: Double): Double =
    min(s, W[11] * d.pow(-W[12]) * ((s + 1).pow(W[13]) - 1) * exp(W[14] * (1 - r)))

  private fun intervalFor(s: Double): Double =
    (s / FACTOR * (DESIRED_RETENTION.pow(1 / DECAY) - 1)).coerceIn(1.0, MAX_INTERVAL_DAYS)

  /**
   * Memory state for a card. Cards studied before the switch to FSRS (SM-2 data, stability 0) are
   * seeded from their SM-2 interval and ease so existing learners keep their progress.
   */
  private fun memoryOf(p: CardProgressEntity): Pair<Double, Double>? =
    when {
      p.stability > 0.0 -> p.stability to p.difficulty
      p.repetitions > 0 || p.lapses > 0 ->
        max(p.intervalDays, 0.5) to (11.0 - (p.easeFactor - 1.3) * 5.0).coerceIn(1.0, 10.0)
      else -> null
    }

  /**
   * @param capDueAtMillis optional latest due time (e.g. the day before the learner's test).
   */
  fun schedule(
    current: CardProgressEntity?,
    questionId: String,
    rating: AnkiRating,
    nowMillis: Long,
    capDueAtMillis: Long? = null,
  ): CardProgressEntity {
    val prev = current ?: CardProgressEntity(questionId = questionId)
    val g = rating.grade
    val memory = memoryOf(prev)

    val (s, d) = nextMemory(prev, memory, g, nowMillis)

    val base =
      prev.copy(
        stability = s,
        difficulty = d,
        lastReviewedAt = nowMillis,
        firstReviewedAt = if (prev.firstReviewedAt == 0L) nowMillis else prev.firstReviewedAt,
      )

    if (rating == AnkiRating.AGAIN) {
      // Lapse: the card is shown again later in this session and is due right away.
      return base.copy(
        repetitions = 0,
        intervalDays = 0.0,
        dueTimestamp = nowMillis,
        lapses = prev.lapses + 1,
        totalIncorrect = prev.totalIncorrect + 1,
      )
    }

    var interval = orderedInterval(prev, memory, rating, nowMillis)
    var due = nowMillis + (interval * MILLIS_PER_DAY).toLong()
    if (capDueAtMillis != null && capDueAtMillis > nowMillis && due > capDueAtMillis) {
      due = capDueAtMillis
      interval = (capDueAtMillis - nowMillis).toDouble() / MILLIS_PER_DAY
    }
    return base.copy(
      repetitions = prev.repetitions + 1,
      intervalDays = interval,
      dueTimestamp = due,
      totalCorrect = prev.totalCorrect + 1,
    )
  }

  private fun nextMemory(
    prev: CardProgressEntity,
    memory: Pair<Double, Double>?,
    g: Int,
    nowMillis: Long,
  ): Pair<Double, Double> {
    if (memory == null) return initialStability(g) to initialDifficulty(g)
    val (s0, d0) = memory
    val elapsedDays = max(0.0, (nowMillis - prev.lastReviewedAt).toDouble() / MILLIS_PER_DAY)
    val r = retrievability(elapsedDays, s0)
    val nextS = if (g == 1) forgetStability(d0, s0, r) else recallStability(d0, s0, r, g)
    return nextS to nextDifficulty(d0, g)
  }

  /**
   * Whole-day interval for [rating], kept strictly ordered Hard < Good < Easy (as Anki does), so
   * the buttons stay meaningful even when stability is tiny, e.g. right after a lapse.
   */
  private fun orderedInterval(
    prev: CardProgressEntity,
    memory: Pair<Double, Double>?,
    rating: AnkiRating,
    nowMillis: Long,
  ): Double {
    fun raw(r: AnkiRating) = intervalFor(nextMemory(prev, memory, r.grade, nowMillis).first).roundToInt()
    var hard = raw(AnkiRating.HARD)
    var good = raw(AnkiRating.GOOD)
    var easy = raw(AnkiRating.EASY)
    hard = min(hard, good)
    good = max(good, hard + 1)
    easy = max(easy, good + 1)
    return when (rating) {
      AnkiRating.HARD -> hard
      AnkiRating.EASY -> easy
      else -> good
    }.toDouble().coerceAtMost(MAX_INTERVAL_DAYS)
  }

  /** Applies a missed exam answer as a lapse on the card's memory model (without a self-rating). */
  fun applyExamMiss(prev: CardProgressEntity, nowMillis: Long): CardProgressEntity {
    val memory = memoryOf(prev)
    val (s, d) =
      if (memory == null) prev.stability to prev.difficulty
      else {
        val (s0, d0) = memory
        val elapsed = max(0.0, (nowMillis - prev.lastReviewedAt).toDouble() / MILLIS_PER_DAY)
        forgetStability(d0, s0, retrievability(elapsed, s0)) to nextDifficulty(d0, 1)
      }
    return prev.copy(
      stability = s,
      difficulty = d,
      repetitions = 0,
      intervalDays = 0.0,
      lapses = prev.lapses + 1,
      dueTimestamp = nowMillis,
      lastReviewedAt = nowMillis,
    )
  }

  /** Previews the interval each rating would produce if the card were rated at [nowMillis]. */
  fun preview(
    current: CardProgressEntity?,
    rating: AnkiRating,
    nowMillis: Long,
    capDueAtMillis: Long? = null,
  ): IntervalPreview {
    if (rating == AnkiRating.AGAIN) return IntervalPreview.LaterThisSession
    val next = schedule(current, current?.questionId.orEmpty(), rating, nowMillis, capDueAtMillis)
    val days = (next.dueTimestamp - nowMillis).toDouble() / MILLIS_PER_DAY
    return when {
      days < 1.0 -> IntervalPreview.Hours((days * 24).roundToInt().coerceAtLeast(1))
      days < 30.0 -> IntervalPreview.Days(days.roundToInt().coerceAtLeast(1))
      else -> IntervalPreview.Months((days / 30.0).roundToInt())
    }
  }
}
