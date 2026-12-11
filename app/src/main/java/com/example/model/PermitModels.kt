package com.example.model

import kotlinx.serialization.Serializable

/** A topic of a question bank, usually one handbook chapter or section. Defined by the bank. */
@Serializable
data class HandbookCategory(
  /** Stable id, unique within the bank; stored with exam history. */
  val id: String,
  val title: String,
  val shortTitle: String,
  /** Handbook chapter(s) the topic covers. */
  val source: String,
  val summary: String,
)

/**
 * Signs the app can draw. Their meanings come from each question bank, since wording and handbook
 * citations differ by jurisdiction.
 */
enum class TrafficSignType(val label: String, val shapeAndColor: String) {
  STOP_OCTAGON(
    label = "Stop Sign (Octagon)",
    shapeAndColor = "Red 8-sided octagon",
  ),
  YIELD_TRIANGLE(
    label = "Yield Sign (Downward Triangle)",
    shapeAndColor = "Red and white downward triangle",
  ),
  SCHOOL_PENTAGON(
    label = "School Zone / Crossing (Pentagon)",
    shapeAndColor = "Yellow 5-sided pentagon",
  ),
  NO_PASSING_PENNANT(
    label = "No Passing Zone (Pennant)",
    shapeAndColor = "Yellow pennant on left side of road",
  ),
  RAILROAD_CIRCLE(
    label = "Railroad Advance Warning (Round)",
    shapeAndColor = "Yellow circle with black X and R R",
  ),
  RAILROAD_CROSSBUCK(
    label = "Railroad Crossbuck",
    shapeAndColor = "White X-shaped crossbuck",
  ),
  WORK_ZONE_ORANGE(
    label = "Construction & Maintenance Work Zone",
    shapeAndColor = "Black symbol/lettering on orange diamond",
  ),
  WARNING_CURVE(
    label = "Curve Ahead (Curve Right)",
    shapeAndColor = "Yellow diamond with black curved arrow",
  ),
  WARNING_MERGE(
    label = "Merging Traffic",
    shapeAndColor = "Yellow diamond with merging arrow",
  ),
  WARNING_SLIPPERY(
    label = "Slippery When Wet",
    shapeAndColor = "Yellow diamond with skidding vehicle symbol",
  ),
  WARNING_TWO_WAY(
    label = "Two-Way Traffic Ahead",
    shapeAndColor = "Yellow diamond with opposing arrows",
  ),
  DO_NOT_ENTER(
    label = "Do Not Enter",
    shapeAndColor = "White square with red circle and white bar",
  ),
  REGULATORY_RECTANGLE(
    label = "Regulatory Sign (Vertical Rectangle)",
    shapeAndColor = "White vertical rectangle with black lettering",
  ),
  GUIDE_GREEN(
    label = "Destination & Distance Guide",
    shapeAndColor = "White lettering on green rectangle",
  ),
  STOP_AHEAD(
    label = "Stop Ahead",
    shapeAndColor = "Yellow diamond with an arrow pointing to a red stop symbol",
  ),
  SIGNAL_AHEAD(
    label = "Signal Ahead",
    shapeAndColor = "Yellow diamond with a traffic light symbol",
  ),
  WARNING_RIGHT_TURN(
    label = "Right Turn",
    shapeAndColor = "Yellow diamond with a right-angle arrow turning right",
  ),
  CROSS_ROAD(
    label = "Cross Road",
    shapeAndColor = "Yellow diamond with a plus-shaped intersection symbol",
  ),
  SIDE_ROAD(
    label = "Side Road",
    shapeAndColor = "Yellow diamond with a road branching off to the right",
  ),
}

enum class AnkiRating(val label: String) {
  AGAIN("Again"),
  HARD("Hard"),
  GOOD("Good"),
  EASY("Easy"),
}

/** Persisted by name in exam_attempts — never rename existing entries. */
enum class ExamMode {
  /**
   * Full practice knowledge test, sized by the bank's exam rules (test-style: no feedback until
   * submitted). The name dates from when every test had 25 questions; it's persisted, so it stays.
   */
  OFFICIAL_25,
  WEAK_TOPIC_DRILL,
  CATEGORY_DRILL,
  /** Practice signs test: identify each sign from its shape and color alone. */
  SIGNS_TEST;

  /** Test-style modes hide feedback until the end and allow navigating/changing answers. */
  val isTestStyle: Boolean
    get() = this == OFFICIAL_25 || this == SIGNS_TEST
}

data class CategoryMastery(
  val category: HandbookCategory,
  val totalCards: Int,
  val reviewedCards: Int,
  val masteredCards: Int,
  /** Studied flashcards due for review now. */
  val dueCards: Int,
  /** Flashcards never studied yet. */
  val newCards: Int,
  val examCorrect: Int,
  val examIncorrect: Int,
  /** Memory-strength estimate from flashcard progress, 0–100. */
  val masteryPct: Int,
  /** Exam/drill accuracy, or null if no exam answers yet. */
  val accuracyPct: Int?,
  val needsAttention: Boolean,
)
