package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.model.ExamMode
import com.example.model.HandbookCategory
import com.example.model.TrafficSignType

@Entity(tableName = "questions")
data class QuestionEntity(
  @PrimaryKey val id: String,
  val category: HandbookCategory,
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
  val easeFactor: Double = 2.5,
  val dueTimestamp: Long = 0L,
  val lapses: Int = 0,
  val totalCorrect: Int = 0,
  val totalIncorrect: Int = 0,
  val lastReviewedAt: Long = 0L,
)

@Entity(tableName = "exam_attempts")
data class ExamAttemptEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val mode: ExamMode,
  val totalQuestions: Int,
  val correctCount: Int,
  val durationSeconds: Int,
  val timestamp: Long,
  val weakestCategory: HandbookCategory? = null,
  val categoryFilter: HandbookCategory? = null,
)

data class QuestionWithProgress(
  @Embedded val question: QuestionEntity,
  @Relation(parentColumn = "id", entityColumn = "questionId") val progress: CardProgressEntity?,
)
