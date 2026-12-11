package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.model.ExamMode
import com.example.model.TrafficSignType

/** Bank that owned all data before banks existed (database v4 and earlier). */
const val LEGACY_BANK_ID = "us-nc"

@Entity(tableName = "questions", indices = [Index("bankId")])
data class QuestionEntity(
  /** "<bankId>/<question id>", so progress from different banks never collides. */
  @PrimaryKey val id: String,
  @ColumnInfo(defaultValue = LEGACY_BANK_ID) val bankId: String,
  /** Category id within the bank. */
  val category: String,
  val handbookSection: String,
  val flashcardPrompt: String,
  val flashcardAnswer: String,
  val questionText: String,
  val optionA: String,
  val optionB: String,
  val optionC: String,
  val optionD: String,
  val correctIndex: Int,
  val explanation: String,
  val signType: TrafficSignType? = null,
) {
  fun options(): List<String> = listOf(optionA, optionB, optionC, optionD)
}

@Entity(tableName = "card_progress")
data class CardProgressEntity(
  @PrimaryKey val questionId: String,
  val repetitions: Int = 0,
  val intervalDays: Double = 0.0,
  /** Legacy SM-2 ease; only used to seed FSRS memory for cards studied before v3. */
  val easeFactor: Double = 2.5,
  val dueTimestamp: Long = 0L,
  val lapses: Int = 0,
  /** Every correct answer, from flashcard self-ratings and exams alike. */
  val totalCorrect: Int = 0,
  val totalIncorrect: Int = 0,
  val lastReviewedAt: Long = 0L,
  /** When the card was first studied as a flashcard; 0 = still new. Drives the daily new-card limit. */
  @ColumnInfo(defaultValue = "0") val firstReviewedAt: Long = 0L,
  /** Objective results from exams and drills only (self-ratings excluded). */
  @ColumnInfo(defaultValue = "0") val examCorrect: Int = 0,
  @ColumnInfo(defaultValue = "0") val examIncorrect: Int = 0,
  /** FSRS memory stability in days (0 = no FSRS state yet). */
  @ColumnInfo(defaultValue = "0") val stability: Double = 0.0,
  /** FSRS difficulty, 1–10 (0 = no FSRS state yet). */
  @ColumnInfo(defaultValue = "0") val difficulty: Double = 0.0,
)

@Entity(tableName = "exam_attempts", indices = [Index("bankId")])
data class ExamAttemptEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(defaultValue = LEGACY_BANK_ID) val bankId: String,
  val mode: ExamMode,
  val totalQuestions: Int,
  val correctCount: Int,
  val durationSeconds: Int,
  val timestamp: Long,
  /** Category ids within the bank. */
  val weakestCategory: String? = null,
  val categoryFilter: String? = null,
  /** Questions actually answered; the rest counted as wrong. */
  @ColumnInfo(defaultValue = "0") val answeredCount: Int = totalQuestions,
)

data class QuestionWithProgress(
  @Embedded val question: QuestionEntity,
  @Relation(parentColumn = "id", entityColumn = "questionId") val progress: CardProgressEntity?,
)
