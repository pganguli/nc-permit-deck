package com.example

import com.example.data.NcHandbookSeedData
import com.example.data.PermitRepository
import com.example.data.local.CardProgressEntity
import com.example.data.local.Converters
import com.example.data.local.QuestionWithProgress
import com.example.domain.ExamGenerator
import com.example.domain.SM2Scheduler
import com.example.model.AnkiRating
import com.example.model.HandbookCategory
import com.example.model.TrafficSignType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermitDomainTest {

  @Test
  fun seedBank_coversAllEightHandbookCategoriesWithPageCitationsAndBalancedAnswers() {
    val all = NcHandbookSeedData.allQuestions
    assertEquals(80, all.size)
    assertEquals(80, all.map { it.id }.toSet().size)

    val byCat = all.groupBy { it.category }
    assertEquals(HandbookCategory.entries.size, byCat.size)

    val pageRegex = Regex("""\(pp?\.\s*\d+(?:[–-]\d+)?(?:,\s*\d+(?:[–-]\d+)?)*\)""")
    val indexCounts = IntArray(4)

    HandbookCategory.entries.forEach { cat ->
      val list = byCat[cat].orEmpty()
      assertEquals("Category $cat should have 10 questions", 10, list.size)
      list.forEach { q ->
        assertTrue("Invalid correctIndex on ${q.id}", q.correctIndex in 0..3)
        indexCounts[q.correctIndex]++
        assertEquals("Options must be 4 distinct choices for ${q.id}", 4, q.options().toSet().size)
        assertTrue("${q.id} explanation must not be blank", q.explanation.isNotBlank())
        assertTrue("${q.id} flashcardPrompt must not be blank", q.flashcardPrompt.isNotBlank())
        assertTrue("${q.id} flashcardAnswer must not be blank", q.flashcardAnswer.isNotBlank())
        assertTrue(
          "${q.id} handbookSection '${q.handbookSection}' must cite exact page numbers",
          pageRegex.containsMatchIn(q.handbookSection),
        )
        assertTrue(
          "${q.id} explanation must cite Dec 2026 NC Driver Handbook",
          q.explanation.contains("Dec 2026 NC Driver Handbook"),
        )
      }
    }

    // Ensure answer positions are well balanced (at least 15 of each A/B/C/D across 80 Qs)
    indexCounts.forEachIndexed { idx, count ->
      assertTrue("Answer option index $idx only used $count times", count >= 15)
    }

    // Ensure all TrafficSignType guide entries cite Dec 2026 Ch. 5/Ch. 4 pages
    TrafficSignType.entries.forEach { sign ->
      assertTrue(
        "Sign $sign meaning must cite handbook chapter & page",
        sign.meaning.contains("Ch.") && sign.meaning.contains("p"),
      )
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
    assertTrue(busDividedQ.flashcardAnswer.contains("4+ lanes with a center turning lane"))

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
    assertTrue(brakeQ.options()[brakeQ.correctIndex].contains("low-range"))
    assertFalse(brakeQ.explanation.contains("pump", ignoreCase = true))

    // Ch. 4, p. 77: Running off pavement (strict handbook steps, no unprinted ditches/trees)
    val offPaveQ = byId.getValue("emg_04")
    assertFalse(offPaveQ.flashcardAnswer.contains("ditches/trees"))

    // Ch. 4, p. 62 & Ch. 5, p. 85: Railroad crossing stall -> evacuate and Blue ENS sign
    val rrStallQ = byId.getValue("emg_06")
    assertTrue(rrStallQ.options()[rrStallQ.correctIndex].contains("Blue ENS sign"))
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
    assertTrue(childQ.options()[childQ.correctIndex].contains("Under age 8 and weighing less than 80 pounds"))

    // Ch. 7, p. 99: Minimum liability limits 30k/60k/25k
    val insQ = byId.getValue("veh_10")
    assertTrue(insQ.handbookSection.contains("p. 99"))
    assertTrue(insQ.options()[insQ.correctIndex].contains("$30,000"))

    // Ch. 1, pp. 12–13: Under-18 phone exception only regarding an emergency situation
    val phoneQ = byId.getValue("lic_10")
    assertTrue(phoneQ.flashcardAnswer.contains("regarding an emergency situation"))
    assertTrue(phoneQ.options()[phoneQ.correctIndex].contains("regarding an emergency situation"))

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
    assertTrue(whiteCaneQ.flashcardAnswer.contains("special consideration"))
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
  fun sm2Scheduler_handlesAgainHardGoodEasyAndPreviews() {
    val t0 = 1_000_000L
    assertEquals("<1m", SM2Scheduler.previewIntervalLabel(null, AnkiRating.AGAIN))
    assertEquals("12h", SM2Scheduler.previewIntervalLabel(null, AnkiRating.HARD))
    assertEquals("1d", SM2Scheduler.previewIntervalLabel(null, AnkiRating.GOOD))
    assertEquals("4d", SM2Scheduler.previewIntervalLabel(null, AnkiRating.EASY))

    val firstGood = SM2Scheduler.schedule(null, "lic_01", AnkiRating.GOOD, t0)
    assertEquals(1, firstGood.repetitions)
    assertEquals(1.0, firstGood.intervalDays, 0.01)

    val secondGood = SM2Scheduler.schedule(firstGood, "lic_01", AnkiRating.GOOD, t0)
    assertEquals(2, secondGood.repetitions)
    assertEquals(6.0, secondGood.intervalDays, 0.01)

    val thirdEasy = SM2Scheduler.schedule(secondGood, "lic_01", AnkiRating.EASY, t0)
    assertEquals(3, thirdEasy.repetitions)
    assertTrue(thirdEasy.intervalDays > secondGood.intervalDays)

    val lapsed = SM2Scheduler.schedule(secondGood, "lic_01", AnkiRating.AGAIN, t0)
    assertEquals(0, lapsed.repetitions)
    assertEquals(1, lapsed.lapses)
    assertEquals(t0, lapsed.dueTimestamp)

    // HARD progression (0.5d -> 2d -> 2.4d) and ease factor floor >= 1.3
    val hard0 = SM2Scheduler.schedule(null, "lic_02", AnkiRating.HARD, t0)
    assertEquals(1, hard0.repetitions)
    assertEquals(0.5, hard0.intervalDays, 0.01)
    val hard1 = SM2Scheduler.schedule(hard0, "lic_02", AnkiRating.HARD, t0)
    assertEquals(2, hard1.repetitions)
    assertEquals(2.0, hard1.intervalDays, 0.01)
    val hard2 = SM2Scheduler.schedule(hard1, "lic_02", AnkiRating.HARD, t0)
    assertEquals(3, hard2.repetitions)
    assertEquals(2.4, hard2.intervalDays, 0.01)

    var floorCard: CardProgressEntity? = null
    repeat(12) { floorCard = SM2Scheduler.schedule(floorCard, "lic_03", AnkiRating.AGAIN, t0) }
    assertEquals(1.3, floorCard!!.easeFactor, 0.001)

    // Month interval label formatting (>= 30 days)
    val longIntervalCard = CardProgressEntity(questionId = "lic_04", repetitions = 3, intervalDays = 25.0, easeFactor = 2.5)
    assertTrue(SM2Scheduler.previewIntervalLabel(longIntervalCard, AnkiRating.GOOD).endsWith("mo"))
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
    assertTrue(drill.all { it.category == HandbookCategory.ALCOHOL_DWI })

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
                lastReviewedAt = 5000L,
              )
            else -> null
          }
        QuestionWithProgress(q, p)
      }

    val masteries = PermitRepository.computeCategoryMasteries(items, nowMillis = 10_000L)
    val rules = masteries.first { it.category == HandbookCategory.RULES_SPEED }
    assertEquals(91, rules.accuracyPct)
    assertEquals(10, rules.masteredCards)
    assertEquals(100, rules.masteryPct)
    assertFalse("Category with 91% accuracy and mastered cards should not flag Needs Focus", rules.needsAttention)

    val points = masteries.first { it.category == HandbookCategory.POINTS_PRIVILEGES }
    assertEquals(0, points.masteredCards)
    assertTrue("Mastery % must be < 100 when cards have more incorrect than correct", points.masteryPct < 100)
    assertTrue(points.needsAttention)
  }
}
