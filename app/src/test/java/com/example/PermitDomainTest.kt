package com.example

import com.example.data.NcHandbookSeedData
import com.example.data.local.CardProgressEntity
import com.example.data.local.Converters
import com.example.data.local.QuestionWithProgress
import com.example.domain.ExamGenerator
import com.example.domain.MasteryCalculator
import com.example.domain.NEW_CARDS_PER_DAY
import com.example.domain.isPassingScore
import com.example.domain.newCardsAllowedToday
import com.example.domain.startOfLocalDay
import com.example.domain.IntervalPreview
import com.example.domain.FsrsScheduler
import com.example.domain.withShuffledOptions
import kotlin.random.Random
import com.example.model.AnkiRating
import com.example.model.HandbookCategory
import com.example.model.TrafficSignType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PermitDomainTest {

  @Test
  fun seedBank_coversAllCategoriesWithPageCitationsAndWellFormedQuestions() {
    val all = NcHandbookSeedData.allQuestions
    assertEquals(all.size, all.map { it.id }.toSet().size)
    assertTrue("Question bank should have at least 80 questions", all.size >= 80)

    val byCat = all.groupBy { it.category }
    val pageRegex = Regex("""\(pp?\.\s*\d+(?:[–-]\d+)?(?:,\s*\d+(?:[–-]\d+)?)*\)""")
    HandbookCategory.entries.forEach { cat ->
      assertTrue("Category $cat needs at least 10 questions", byCat[cat].orEmpty().size >= 10)
    }
    all.forEach { q ->
      assertTrue("Invalid correctIndex on ${q.id}", q.correctIndex in 0..3)
      assertEquals("Options must be 4 distinct choices for ${q.id}", 4, q.options().toSet().size)
      assertTrue("${q.id} explanation must not be blank", q.explanation.isNotBlank())
      assertTrue("${q.id} flashcardPrompt must not be blank", q.flashcardPrompt.isNotBlank())
      assertTrue("${q.id} flashcardAnswer must not be blank", q.flashcardAnswer.isNotBlank())
      assertTrue(
        "${q.id} handbookSection '${q.handbookSection}' must cite page numbers",
        pageRegex.containsMatchIn(q.handbookSection),
      )
      assertFalse(
        "${q.id} explanation should not hard-code the handbook edition",
        q.explanation.contains("Dec 2026"),
      )
    }

    TrafficSignType.entries.forEach { sign ->
      assertTrue(
        "Sign $sign meaning must cite handbook chapter & page",
        sign.meaning.contains("Ch.") && sign.meaning.contains("p"),
      )
    }
  }

  @Test
  fun seedBank_answerLengthIsNotACue() {
    val all = NcHandbookSeedData.allQuestions
    val correctIsStrictlyLongest =
      all.count { q ->
        val correct = q.options()[q.correctIndex].length
        q.options().filterIndexed { i, _ -> i != q.correctIndex }.all { it.length < correct }
      }
    // Random chance is 25%; allow a little slack but nothing like the old 86%.
    assertTrue(
      "Correct answer is strictly the longest in $correctIsStrictlyLongest of ${all.size} questions",
      correctIsStrictlyLongest * 100 <= all.size * 30,
    )
  }

  @Test
  fun signQuestions_doNotDescribeTheSignInTheQuestionText() {
    val giveaways = listOf("octagon", "triangle", "pentagon", "pennant", "8-sided", "five-sided", "red circle")
    NcHandbookSeedData.allQuestions
      .filter { it.signType != null }
      .forEach { q ->
        giveaways.forEach { word ->
          assertFalse(
            "${q.id} question text gives away the sign with '$word'",
            q.questionText.contains(word, ignoreCase = true),
          )
        }
      }
  }

  @Test
  fun seedBank_verifiesDec2026HandbookFactsAndRemovesUnprintedClaims() {
    val byId = NcHandbookSeedData.allQuestions.associateBy { it.id }

    // Ch. 1, pp. 12–13: Level 1 hold period 9 months, 60 hrs (10 night)
    val gdlQ = byId.getValue("lic_04")
    assertTrue(gdlQ.flashcardAnswer.contains("9 months"))
    assertTrue(gdlQ.flashcardAnswer.contains("60 hours"))

    // Ch. 1, p. 15: Lose Control, Lose Your License (>10 consecutive days suspension; no unprinted dropout claim)
    val schoolQ = byId.getValue("lic_08")
    assertTrue(schoolQ.handbookSection.contains("15"))
    assertTrue(schoolQ.options()[schoolQ.correctIndex].contains("10 consecutive days"))
    assertFalse(schoolQ.explanation.contains("drops out"))

    // Ch. 2, p. 31: Adult BAC 0.08 or more; CMV 0.04 or more
    val bacQ = byId.getValue("dwi_01")
    assertTrue(bacQ.options()[bacQ.correctIndex].contains("0.08"))
    val cmvQ = byId.getValue("dwi_03")
    assertTrue(cmvQ.options()[cmvQ.correctIndex].contains("0.04"))

    // Ch. 4, p. 42: Only time sobers up a drinker (no unprinted 1 drink/hr claim)
    val soberQ = byId.getValue("dwi_07")
    assertTrue(soberQ.options()[soberQ.correctIndex].contains("Time"))
    assertFalse(soberQ.explanation.contains("one standard drink per hour"))

    // Ch. 3, p. 34: Passing stopped school bus = 5 DMV points; 12 points suspends; Driver Improvement Clinic
    val busPtsQ = byId.getValue("pts_02")
    assertTrue(busPtsQ.options()[busPtsQ.correctIndex].contains("school bus", ignoreCase = true))
    val clinicQ = byId.getValue("pts_05")
    assertFalse(clinicQ.explanation.contains("schedule a conference"))
    assertTrue(clinicQ.explanation.contains("assigned to a driver improvement clinic"))
    assertTrue(clinicQ.flashcardAnswer.contains("$83.50"))

    // Ch. 3, p. 36: >15 mph over at >55 mph (no unprinted 80 mph claim)
    val speedRevQ = byId.getValue("pts_07")
    assertFalse(speedRevQ.explanation.contains("80 mph"))

    // Ch. 4, pp. 47, 53, 63: Speed limits + p. 63 unpaved citation in explanation
    val speedLimitQ = byId.getValue("rul_01")
    assertTrue(speedLimitQ.handbookSection.contains("63"))
    assertTrue(speedLimitQ.explanation.contains("63"))

    // Ch. 4, p. 57: Uncontrolled intersections (not 4-way stop sign); straight-ahead over left turn
    val rightWayQ = byId.getValue("rul_04")
    assertFalse(rightWayQ.questionText.contains("4-way stop"))
    assertTrue(rightWayQ.options()[rightWayQ.correctIndex].contains("right", ignoreCase = true))

    // Ch. 4, p. 56: No parking within 15 ft of hydrant / 25 ft curb line
    val parkQ = byId.getValue("rul_07")
    assertTrue(parkQ.handbookSection.contains("p. 56"))
    assertTrue(parkQ.options()[parkQ.correctIndex].contains("15 feet"))

    // Ch. 4, p. 55: Passing on curve/hill requires 500 ft clear view ahead
    val passQ = byId.getValue("rul_09")
    assertTrue(passQ.options()[passQ.correctIndex].contains("500 feet"))

    // Ch. 5, pp. 85 & 87: Yellow school pentagon (not fluorescent yellow-green)
    val schoolSignQ = byId.getValue("sgn_03")
    assertFalse(schoolSignQ.questionText.contains("fluorescent yellow-green"))
    assertTrue(schoolSignQ.signType == TrafficSignType.SCHOOL_PENTAGON)

    // Ch. 4 & 5, pp. 61, 84, 86: Crossbuck sign replaces unprinted Slow-Moving Vehicle emblem; Do Not Enter omits p. 88
    val doNotEnterQ = byId.getValue("sgn_08")
    assertFalse(doNotEnterQ.handbookSection.contains("88"))
    assertFalse(doNotEnterQ.explanation.contains("88"))
    val crossbuckQ = byId.getValue("sgn_09")
    assertTrue(crossbuckQ.signType == TrafficSignType.RAILROAD_CROSSBUCK)

    // Ch. 4, pp. 47–48: School bus stop law (4+ lanes w/ center turn lane -> only following stops)
    val busUndividedQ = byId.getValue("shr_01")
    assertTrue(busUndividedQ.explanation.contains("2-lane") || busUndividedQ.explanation.contains("two-lane"))
    val busDividedQ = byId.getValue("shr_02")
    assertTrue(busDividedQ.options()[busDividedQ.correctIndex].contains("Only traffic following"))

    // Ch. 6, pp. 89–90: Safest way to pass bicyclist is to change lanes (no unprinted 4-ft no-passing claim)
    val bikeQ = byId.getValue("shr_05")
    assertTrue(bikeQ.options()[bikeQ.correctIndex].contains("Change lanes"))
    assertFalse(bikeQ.explanation.contains("4 feet"))

    // Ch. 4, p. 72: Hydroplaning 30 mph in 1/8 inch of water
    val hydroQ = byId.getValue("emg_02")
    assertTrue(hydroQ.flashcardAnswer.contains("30 mph"))
    assertTrue(hydroQ.flashcardAnswer.contains("1/8 inch"))

    // Ch. 4, p. 75: Brake failure (automatic -> emergency brake + low-range; manual -> lower gear + clutch + emergency brake)
    val brakeQ = byId.getValue("emg_05")
    assertTrue(brakeQ.options()[brakeQ.correctIndex].contains("low gear"))
    assertTrue(brakeQ.explanation.contains("low-range"))
    assertFalse(brakeQ.explanation.contains("pump", ignoreCase = true))

    // Ch. 4, p. 77: Running off pavement (strict handbook steps, no unprinted ditches/trees)
    val offPaveQ = byId.getValue("emg_04")
    assertFalse(offPaveQ.flashcardAnswer.contains("ditches/trees"))

    // Ch. 4, p. 62 & Ch. 5, p. 85: Railroad crossing stall -> evacuate and Blue ENS sign
    val rrStallQ = byId.getValue("emg_06")
    assertTrue(rrStallQ.options()[rrStallQ.correctIndex].contains("away from the tracks"))
    assertTrue(rrStallQ.flashcardAnswer.contains("ENS"))
    assertFalse(rrStallQ.flashcardAnswer.contains("(if a train approaches"))

    // Ch. 5, pp. 85 & 87: Guide sign cites p. 85 (not p. 84) & Curve sign matches Curve Right
    assertTrue(TrafficSignType.GUIDE_GREEN.meaning.contains("p. 85"))
    assertFalse(TrafficSignType.GUIDE_GREEN.meaning.contains("84"))
    assertTrue(TrafficSignType.WARNING_CURVE.label.contains("Curve Right"))

    // Ch. 4, pp. 65 & 71: High beams 200 ft / low beams 75 ft (no unprinted 500/200 dimming claim)
    val headlightQ = byId.getValue("emg_07")
    assertTrue(headlightQ.options()[headlightQ.correctIndex].contains("200 feet"))
    assertFalse(headlightQ.explanation.contains("20-181"))

    // Ch. 4, p. 66: Minimum tire tread depth < 1/16 inch (no unprinted penny claim)
    val treadQ = byId.getValue("veh_01")
    assertTrue(treadQ.options()[treadQ.correctIndex].contains("1/16"))
    assertFalse(treadQ.explanation.contains("Lincoln"))

    // Ch. 4, pp. 44–45: Child passenger restraint (<8 yrs and <80 lbs)
    val childQ = byId.getValue("veh_03")
    assertTrue(childQ.options()[childQ.correctIndex].contains("Under age 8 and under 80 pounds"))

    // Ch. 7, p. 99: Minimum liability limits 30k/60k/25k
    val insQ = byId.getValue("veh_10")
    assertTrue(insQ.handbookSection.contains("p. 99"))
    assertTrue(insQ.options()[insQ.correctIndex].contains("$30,000"))

    // Ch. 1, pp. 12–13: Under-18 phone exception only regarding an emergency situation
    val phoneQ = byId.getValue("lic_10")
    assertTrue(phoneQ.flashcardAnswer.contains("emergency"))
    assertTrue(phoneQ.options()[phoneQ.correctIndex].contains("emergency"))

    // Ch. 2, pp. 31–33: Under-21 rule states any alcohol/drugs, not 'zero tolerance'
    assertFalse(HandbookCategory.ALCOHOL_DWI.summary.contains("zero tolerance", ignoreCase = true))

    // Ch. 5, p. 83: YIELD triangle yields to traffic on the intersecting street
    val yieldQ = byId.getValue("sgn_02")
    assertTrue(yieldQ.flashcardAnswer.contains("traffic on the intersecting street"))
    assertTrue(TrafficSignType.YIELD_TRIANGLE.meaning.contains("traffic on the intersecting street"))

    // Ch. 4, pp. 46–49, 52, 65: Strict sharing-the-road and headlight wording
    val bus4LaneQ = byId.getValue("shr_02")
    assertFalse(bus4LaneQ.options()[bus4LaneQ.correctIndex].contains("proceed with caution"))
    val moveOverQ = byId.getValue("shr_03")
    assertFalse(moveOverQ.explanation.contains("unable to move over", ignoreCase = true))
    val whiteCaneQ = byId.getValue("shr_04")
    assertTrue(whiteCaneQ.explanation.contains("special consideration"))
    val funeralQ = byId.getValue("shr_10")
    assertFalse(funeralQ.explanation.contains("on the left", ignoreCase = true))
    assertTrue(headlightQ.questionText.contains("see a person"))
  }

  @Test
  fun converters_safelyHandleUnknownOrNullNullableEnums() {
    val converters = Converters()
    assertEquals(TrafficSignType.STOP_OCTAGON, converters.toSignType("STOP_OCTAGON"))
    assertEquals(null, converters.toSignType("SLOW_MOVING_VEHICLE"))
    assertEquals(null, converters.toSignType(null))
    assertEquals(HandbookCategory.RULES_SPEED, converters.toNullableCategory("RULES_SPEED"))
    assertEquals(null, converters.toNullableCategory("REMOVED_CATEGORY"))
  }

  @Test
  fun official25Exam_includesEveryHandbookCategoryAndFills25EvenWhenOneCategorySmall() {
    val items =
      NcHandbookSeedData.allQuestions.map { QuestionWithProgress(question = it, progress = null) }
    val exam = ExamGenerator.generateOfficial25(items)
    assertEquals(25, exam.size)
    assertEquals(25, exam.map { it.id }.toSet().size)
    val coveredCategories = exam.map { it.category }.toSet()
    assertEquals(HandbookCategory.entries.toSet(), coveredCategories)

    // Partial pool where LICENSING_GDL only has 1 question should still fill 25 total
    val partialPool =
      items.filter { it.question.category != HandbookCategory.LICENSING_GDL || it.question.id == "lic_01" }
    val partialExam = ExamGenerator.generateOfficial25(partialPool)
    assertEquals(25, partialExam.size)
    assertEquals(25, partialExam.map { it.id }.toSet().size)
    assertTrue(partialExam.any { it.category == HandbookCategory.LICENSING_GDL })
  }

  @Test
  fun weakTopicDrill_targetsHighestErrorCategoryAndHandlesZeroCount() {
    val items =
      NcHandbookSeedData.allQuestions.map { q ->
        val p =
          if (q.category == HandbookCategory.ALCOHOL_DWI) {
            CardProgressEntity(questionId = q.id, totalIncorrect = 4, lapses = 2)
          } else {
            CardProgressEntity(questionId = q.id, totalCorrect = 5, repetitions = 3)
          }
        QuestionWithProgress(q, p)
      }
    val drill = ExamGenerator.generateWeakTopicDrill(items, targetCategory = null, count = 10)
    assertEquals(10, drill.size)
    assertEquals(10, drill.map { it.id }.toSet().size)
    // Weakest topic dominates, but untargeted drills mix topics (at most 60% from one).
    val byCat = drill.groupingBy { it.category }.eachCount()
    assertEquals(6, byCat[HandbookCategory.ALCOHOL_DWI])
    assertTrue(byCat.size > 1)

    val signsDrill =
      ExamGenerator.generateWeakTopicDrill(
        items,
        targetCategory = HandbookCategory.SIGNS_MARKINGS,
        count = 10,
      )
    assertEquals(10, signsDrill.size)
    assertTrue(signsDrill.all { it.category == HandbookCategory.SIGNS_MARKINGS })

    assertTrue(ExamGenerator.generateWeakTopicDrill(items, count = 0).isEmpty())
    assertTrue(ExamGenerator.generateWeakTopicDrill(emptyList(), count = 10).isEmpty())

    // Category smaller than requested count returns available unique items cleanly
    val tinyCategoryPool = items.filter { it.question.category == HandbookCategory.SIGNS_MARKINGS }.take(4)
    val tinyDrill =
      ExamGenerator.generateWeakTopicDrill(
        tinyCategoryPool,
        targetCategory = HandbookCategory.SIGNS_MARKINGS,
        count = 10,
      )
    assertEquals(4, tinyDrill.size)
    assertEquals(4, tinyDrill.map { it.id }.toSet().size)
  }

  @Test
  fun categoryMastery_clearsNeedsAttentionAndKeepsMasteredConsistent() {
    val items =
      NcHandbookSeedData.allQuestions.map { q ->
        val p =
          when (q.category) {
            HandbookCategory.RULES_SPEED ->
              CardProgressEntity(
                questionId = q.id,
                repetitions = 3,
                intervalDays = 7.0,
                lapses = 0,
                totalCorrect = 2,
                totalIncorrect = if (q.id == "rul_01" || q.id == "rul_02") 1 else 0,
                examCorrect = 2,
                examIncorrect = if (q.id == "rul_01" || q.id == "rul_02") 1 else 0,
                lastReviewedAt = 5000L,
              )
            HandbookCategory.POINTS_PRIVILEGES ->
              // More misses than hits: must NOT count as 100% mastered even if reps >= 2
              CardProgressEntity(
                questionId = q.id,
                repetitions = 2,
                intervalDays = 6.0,
                lapses = 0,
                totalCorrect = 2,
                totalIncorrect = 4,
                examCorrect = 2,
                examIncorrect = 4,
                lastReviewedAt = 5000L,
              )
            else -> null
          }
        QuestionWithProgress(q, p)
      }

    val masteries = MasteryCalculator.compute(items, nowMillis = 10_000L)
    val rules = masteries.first { it.category == HandbookCategory.RULES_SPEED }
    // Every card answered right twice on exams; rul_01 and rul_02 also missed once each.
    val expectedAccuracy = Math.round(rules.totalCards * 2 * 100.0 / (rules.totalCards * 2 + 2)).toInt()
    assertEquals(expectedAccuracy, rules.accuracyPct)
    assertEquals(rules.totalCards, rules.masteredCards)
    assertEquals(100, rules.masteryPct)
    assertFalse("High accuracy with mastered cards should not flag Needs Focus", rules.needsAttention)

    val points = masteries.first { it.category == HandbookCategory.POINTS_PRIVILEGES }
    assertEquals(0, points.masteredCards)
    assertTrue("Mastery % must be < 100 when cards have more incorrect than correct", points.masteryPct < 100)
    assertTrue(points.needsAttention)
  }

  @Test
  fun categoryMastery_singleCorrectReviewInFreshTopicIsNotFlaggedWeak() {
    val firstSign = NcHandbookSeedData.allQuestions.first { it.category == HandbookCategory.SIGNS_MARKINGS }
    val items =
      NcHandbookSeedData.allQuestions.map { q ->
        val p =
          if (q.id == firstSign.id) FsrsScheduler.schedule(null, q.id, AnkiRating.GOOD, 1_000L)
          else null
        QuestionWithProgress(q, p)
      }
    val signs = MasteryCalculator.compute(items, nowMillis = 1_000L)
      .first { it.category == HandbookCategory.SIGNS_MARKINGS }
    assertEquals(1, signs.reviewedCards)
    assertNull("Flashcard self-ratings must not count as exam accuracy", signs.accuracyPct)
    assertFalse("One correct card must not flag a whole topic as weak", signs.needsAttention)

    // A single AGAIN isn't enough evidence either...
    fun signsWithMisses(n: Int): Boolean {
      val missIds =
        NcHandbookSeedData.allQuestions.filter { it.category == HandbookCategory.SIGNS_MARKINGS }.take(n).map { it.id }.toSet()
      val withMisses = items.map {
        if (it.question.id in missIds) it.copy(progress = FsrsScheduler.schedule(null, it.question.id, AnkiRating.AGAIN, 1_000L))
        else it
      }
      return MasteryCalculator.compute(withMisses, nowMillis = 1_000L)
        .first { it.category == HandbookCategory.SIGNS_MARKINGS }
        .needsAttention
    }
    assertFalse("One miss must not flag a whole topic", signsWithMisses(1))
    // ...but repeated misses across several cards do.
    assertTrue(signsWithMisses(3))
  }

  @Test
  fun passingScore_usesExactEightyPercentBoundary() {
    assertTrue(isPassingScore(20, 25))
    assertFalse(isPassingScore(19, 25))
    assertTrue(isPassingScore(8, 10))
    assertFalse(isPassingScore(0, 0))
  }

  @Test
  fun shuffledOptions_keepTheSameCorrectAnswerAndVaryPosition() {
    val q = NcHandbookSeedData.allQuestions.first()
    val correctText = q.options()[q.correctIndex]
    val positions = mutableSetOf<Int>()
    repeat(40) { seed ->
      val shuffled = q.withShuffledOptions(Random(seed))
      assertEquals(correctText, shuffled.options()[shuffled.correctIndex])
      assertEquals(q.options().toSet(), shuffled.options().toSet())
      positions += shuffled.correctIndex
    }
    assertEquals("Correct answer should land in every position", 4, positions.size)
  }

  @Test
  fun signsTest_coversEverySignWithDistinctMeaningsAndNoOverlappingRailroadOptions() {
    val test = ExamGenerator.generateSignsTest(Random(7))
    assertEquals(TrafficSignType.entries.size, test.size)
    assertEquals(TrafficSignType.entries.toSet(), test.mapNotNull { it.signType }.toSet())
    test.forEach { q ->
      val sign = q.signType!!
      assertEquals(sign.shortMeaning, q.options()[q.correctIndex])
      assertEquals(4, q.options().toSet().size)
      assertTrue(ExamGenerator.isSyntheticSignQuestion(q.id))
      val rail = setOf(TrafficSignType.RAILROAD_CIRCLE.shortMeaning, TrafficSignType.RAILROAD_CROSSBUCK.shortMeaning)
      assertTrue("Both railroad meanings offered for ${q.id}", q.options().count { it in rail } <= 1)
    }
  }

  @Test
  fun newCardsAllowedToday_countsOnlyCardsFirstStudiedToday() {
    val now = 1_000L * FsrsScheduler.MILLIS_PER_DAY
    val today = startOfLocalDay(now)
    val studiedToday = List(5) { CardProgressEntity(questionId = "t$it", firstReviewedAt = today + 1) }
    val studiedBefore = List(30) { CardProgressEntity(questionId = "b$it", firstReviewedAt = today - 1) }
    assertEquals(NEW_CARDS_PER_DAY - 5, newCardsAllowedToday(studiedToday + studiedBefore + null, now))
    val tooMany = List(NEW_CARDS_PER_DAY + 3) { CardProgressEntity(questionId = "x$it", firstReviewedAt = today) }
    assertEquals(0, newCardsAllowedToday(tooMany, now))
  }

  private val day = FsrsScheduler.MILLIS_PER_DAY

  @Test
  fun fsrs_newCardIntervalsAndPreviewsFollowDefaultWeights() {
    val t0 = 100 * day
    assertEquals(IntervalPreview.LaterThisSession, FsrsScheduler.preview(null, AnkiRating.AGAIN, t0))
    assertEquals(IntervalPreview.Days(1), FsrsScheduler.preview(null, AnkiRating.HARD, t0))
    assertEquals(IntervalPreview.Days(4), FsrsScheduler.preview(null, AnkiRating.GOOD, t0))
    assertEquals(IntervalPreview.Days(14), FsrsScheduler.preview(null, AnkiRating.EASY, t0))

    val good = FsrsScheduler.schedule(null, "q", AnkiRating.GOOD, t0)
    assertEquals(1, good.repetitions)
    assertEquals(3.7145, good.stability, 1e-4)
    assertEquals(t0, good.firstReviewedAt)

    // Reviewed when due, stability and interval grow substantially.
    val second = FsrsScheduler.schedule(good, "q", AnkiRating.GOOD, good.dueTimestamp)
    assertEquals(2, second.repetitions)
    assertTrue(second.stability > 10.0)
    assertTrue(second.intervalDays > good.intervalDays * 2)

    // For a reviewed card, Hard < Good < Easy.
    fun days(r: AnkiRating) =
      FsrsScheduler.preview(second, r, second.dueTimestamp).let {
        when (it) {
          is IntervalPreview.Days -> it.days
          is IntervalPreview.Months -> it.months * 30
          else -> 0
        }
      }
    assertTrue(days(AnkiRating.HARD) < days(AnkiRating.GOOD))
    assertTrue(days(AnkiRating.GOOD) < days(AnkiRating.EASY))

    // Right after a lapse stability is tiny, but the buttons must still differ.
    val lapsed = FsrsScheduler.schedule(second, "q", AnkiRating.AGAIN, second.dueTimestamp)
    val soon = lapsed.lastReviewedAt + 60_000L
    val h = FsrsScheduler.preview(lapsed, AnkiRating.HARD, soon)
    val g = FsrsScheduler.preview(lapsed, AnkiRating.GOOD, soon)
    val e = FsrsScheduler.preview(lapsed, AnkiRating.EASY, soon)
    assertEquals(3, setOf(h, g, e).size)
  }

  @Test
  fun fsrs_lapseResetsStreakAndShrinksStability() {
    val t0 = 100 * day
    val good = FsrsScheduler.schedule(null, "q", AnkiRating.GOOD, t0)
    val second = FsrsScheduler.schedule(good, "q", AnkiRating.GOOD, good.dueTimestamp)
    val lapsed = FsrsScheduler.schedule(second, "q", AnkiRating.AGAIN, second.dueTimestamp)
    assertEquals(0, lapsed.repetitions)
    assertEquals(1, lapsed.lapses)
    assertEquals(second.dueTimestamp, lapsed.dueTimestamp)
    assertTrue(lapsed.stability < second.stability)
    assertTrue(lapsed.difficulty > second.difficulty)

    var card: CardProgressEntity? = null
    repeat(12) { card = FsrsScheduler.schedule(card, "q", AnkiRating.AGAIN, t0 + it * day) }
    val final = checkNotNull(card)
    assertTrue(final.difficulty in 1.0..10.0)
    assertTrue(final.stability > 0.0)
  }

  @Test
  fun fsrs_earlyReviewDoesNotInflateIntervals() {
    val t0 = 10 * day
    val first = FsrsScheduler.schedule(null, "q", AnkiRating.GOOD, t0)
    val second = FsrsScheduler.schedule(first, "q", AnkiRating.GOOD, first.dueTimestamp)
    val reviewedAt = first.dueTimestamp

    // Cram again an hour later: retrievability is ~1, so memory barely grows.
    val early = FsrsScheduler.schedule(second, "q", AnkiRating.GOOD, reviewedAt + day / 24)
    assertTrue("Early review inflated ${second.intervalDays} → ${early.intervalDays}", early.intervalDays <= second.intervalDays + 1)
    assertTrue(early.stability < second.stability * 1.05)

    // The same rating when due grows it a lot.
    val onTime = FsrsScheduler.schedule(second, "q", AnkiRating.GOOD, second.dueTimestamp)
    assertTrue(onTime.intervalDays > second.intervalDays * 1.5)
  }

  @Test
  fun fsrs_seedsLegacySm2CardsAndHonoursTestDateCap() {
    val now = 100 * day
    val legacy =
      CardProgressEntity(questionId = "q", repetitions = 3, intervalDays = 10.0, easeFactor = 2.5, lastReviewedAt = now - 10 * day, dueTimestamp = now, firstReviewedAt = 1L)
    val next = FsrsScheduler.schedule(legacy, "q", AnkiRating.GOOD, now)
    assertTrue("Legacy progress should carry over", next.intervalDays > 10.0)
    assertTrue(next.stability > 0.0 && next.difficulty in 1.0..10.0)

    val cap = now + 3 * day
    val capped = FsrsScheduler.schedule(legacy, "q", AnkiRating.GOOD, now, capDueAtMillis = cap)
    assertEquals(cap, capped.dueTimestamp)
    assertTrue(capped.intervalDays <= 3.0)
    assertEquals(IntervalPreview.Days(3), FsrsScheduler.preview(legacy, AnkiRating.EASY, now, cap))
  }
}
