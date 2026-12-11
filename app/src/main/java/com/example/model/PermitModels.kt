package com.example.model

enum class HandbookCategory(
  val title: String,
  val shortTitle: String,
  val handbookChapter: String,
  val summary: String,
) {
  LICENSING_GDL(
    title = "Licensing & GDL",
    shortTitle = "Licensing",
    handbookChapter = "Ch. 1: Your License",
    summary = "Permit tests, Level 1-3 GDL rules, curfews, and new-resident requirements.",
  ),
  ALCOHOL_DWI(
    title = "Alcohol, DWI & Chemical Testing",
    shortTitle = "DWI Laws",
    handbookChapter = "Ch. 2: Alcohol & the Law",
    summary = "BAC limits (0.08%, 0.04%, any alcohol/drugs under 21), test refusals, and DWI penalties.",
  ),
  POINTS_PRIVILEGES(
    title = "Points & Suspensions",
    shortTitle = "Points",
    handbookChapter = "Ch. 3: Driving Privilege",
    summary = "12-point suspension rule, violation point schedule, and Driver Improvement Clinics.",
  ),
  RULES_SPEED(
    title = "Rules of the Road & Speed",
    shortTitle = "Road Rules",
    handbookChapter = "Ch. 4: Your Driving",
    summary = "Statutory speed limits, right-of-way, following distance, passing, and parking rules.",
  ),
  SIGNS_MARKINGS(
    title = "Signs, Signals & Markings",
    shortTitle = "Signs",
    handbookChapter = "Ch. 5: Signals & Signs",
    summary = "Sign shapes and colors, traffic lights, flashing beacons, and pavement markings.",
  ),
  SHARING_ROAD(
    title = "Sharing the Road & Work Zones",
    shortTitle = "Sharing Road",
    handbookChapter = "Ch. 4 & 6: Sharing Road",
    summary = "School bus stop law, Move Over law, pedestrians, cyclists, trucks, and work zones.",
  ),
  EMERGENCIES_WEATHER(
    title = "Emergencies & Night Driving",
    shortTitle = "Emergencies",
    handbookChapter = "Ch. 4 & 5: Hazards",
    summary = "Skids, hydroplaning, brake/tire failures, rail crossings, and headlight rules.",
  ),
  VEHICLE_DMV(
    title = "Equipment, Insurance & DMV",
    shortTitle = "Equipment",
    handbookChapter = "Ch. 4 & 7: Equipment/DMV",
    summary = "Seatbelts, child restraints, tire tread, inspections, insurance limits, and DMV rules.",
  ),
}

enum class TrafficSignType(
  val label: String,
  val shapeAndColor: String,
  val meaning: String,
  /** Concise answer text used by the practice signs test. */
  val shortMeaning: String,
) {
  STOP_OCTAGON(
    label = "Stop Sign (Octagon)",
    shapeAndColor = "Red 8-sided octagon",
    meaning = "Come to a complete stop before entering the crosswalk or intersection (Ch. 5, p. 83).",
    shortMeaning = "Stop completely",
  ),
  YIELD_TRIANGLE(
    label = "Yield Sign (Downward Triangle)",
    shapeAndColor = "Red and white downward triangle",
    meaning = "Slow down and yield the right-of-way to traffic on the intersecting street (stop and wait if needed to avoid interfering) (Ch. 5, p. 83).",
    shortMeaning = "Yield the right-of-way",
  ),
  SCHOOL_PENTAGON(
    label = "School Zone / Crossing (Pentagon)",
    shapeAndColor = "Yellow 5-sided pentagon",
    meaning = "School zone or school crossing ahead; watch carefully for children (Ch. 5, pp. 85, 87).",
    shortMeaning = "School zone or school crossing",
  ),
  NO_PASSING_PENNANT(
    label = "No Passing Zone (Pennant)",
    shapeAndColor = "Yellow pennant on left side of road",
    meaning = "Marks the beginning of a no-passing zone on the left side of the highway (Ch. 5, pp. 84, 87).",
    shortMeaning = "Start of a no-passing zone",
  ),
  RAILROAD_CIRCLE(
    label = "Railroad Advance Warning (Round)",
    shapeAndColor = "Yellow circle with black X and R R",
    meaning = "Advance warning of a railroad crossing ahead; prepare to look, listen, and stop (Ch. 5, pp. 84, 87).",
    shortMeaning = "Railroad crossing ahead",
  ),
  RAILROAD_CROSSBUCK(
    label = "Railroad Crossbuck",
    shapeAndColor = "White X-shaped crossbuck",
    meaning = "Located at the tracks; yield to any approaching train even without gates or lights (Ch. 4, p. 61; Ch. 5, pp. 84, 86).",
    shortMeaning = "Railroad crossing here — yield to trains",
  ),
  WORK_ZONE_ORANGE(
    label = "Construction & Maintenance Work Zone",
    shapeAndColor = "Black symbol/lettering on orange diamond",
    meaning = "Reserved for construction, maintenance, and work zones; slow down and watch for workers (Ch. 4, p. 70; Ch. 5, pp. 84, 87).",
    shortMeaning = "Construction or work zone",
  ),
  WARNING_CURVE(
    label = "Curve Ahead (Curve Right)",
    shapeAndColor = "Yellow diamond with black curved arrow",
    meaning = "Warns of a curve ahead so drivers adjust speed safely before entering (Ch. 5, p. 87).",
    shortMeaning = "Curve ahead",
  ),
  WARNING_MERGE(
    label = "Merging Traffic",
    shapeAndColor = "Yellow diamond with merging arrow",
    meaning = "Traffic is merging ahead; adjust speed and lane position to allow safe merging (Ch. 5, pp. 84, 87).",
    shortMeaning = "Merging traffic ahead",
  ),
  WARNING_SLIPPERY(
    label = "Slippery When Wet",
    shapeAndColor = "Yellow diamond with skidding vehicle symbol",
    meaning = "Roadway becomes slippery when wet; slow down and avoid sudden braking (Ch. 5, pp. 84, 87).",
    shortMeaning = "Slippery when wet",
  ),
  WARNING_TWO_WAY(
    label = "Two-Way Traffic Ahead",
    shapeAndColor = "Yellow diamond with opposing arrows",
    meaning = "Divided highway is ending; traffic moves in both directions ahead (Ch. 5, pp. 84, 87).",
    shortMeaning = "Two-way traffic ahead",
  ),
  DO_NOT_ENTER(
    label = "Do Not Enter",
    shapeAndColor = "White square with red circle and white bar",
    meaning = "Prohibits entry into a one-way roadway or exit ramp against traffic (Ch. 4, p. 65; Ch. 5, p. 86).",
    shortMeaning = "Do not enter",
  ),
  REGULATORY_RECTANGLE(
    label = "Regulatory Sign (Vertical Rectangle)",
    shapeAndColor = "White vertical rectangle with black lettering",
    meaning = "States traffic laws such as speed limits, turn rules, and parking rules (Ch. 5, pp. 83, 86).",
    shortMeaning = "A traffic law, such as a speed limit",
  ),
  GUIDE_GREEN(
    label = "Destination & Distance Guide",
    shapeAndColor = "White lettering on green rectangle",
    meaning = "Provides directional, destination, and distance information (Ch. 5, p. 85).",
    shortMeaning = "Directions and distances",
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
  /** 25-question practice knowledge test (test-style: no feedback until submitted). */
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
