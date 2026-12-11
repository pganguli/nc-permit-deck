package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PermitDao {
  @Transaction
  @Query("SELECT * FROM questions ORDER BY category, id")
  fun getAllQuestionsWithProgress(): Flow<List<QuestionWithProgress>>

  @Query("SELECT * FROM questions ORDER BY category, id")
  suspend fun getAllQuestionsOnce(): List<QuestionEntity>

  @Query("SELECT COUNT(*) FROM questions") suspend fun getQuestionCount(): Int

  @Query("SELECT * FROM card_progress WHERE questionId = :questionId")
  suspend fun getProgressForQuestion(questionId: String): CardProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertQuestions(questions: List<QuestionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCardProgress(progress: CardProgressEntity)

  @Query("SELECT * FROM exam_attempts ORDER BY timestamp DESC")
  fun getAllExamAttempts(): Flow<List<ExamAttemptEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExamAttempt(attempt: ExamAttemptEntity): Long

  @Query("DELETE FROM card_progress") suspend fun clearAllCardProgress()

  @Query("DELETE FROM exam_attempts") suspend fun clearAllExamAttempts()

  @Transaction
  suspend fun clearAllProgressAndAttempts() {
    clearAllCardProgress()
    clearAllExamAttempts()
  }
}
