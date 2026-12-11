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
  @Query("SELECT * FROM questions WHERE bankId = :bankId ORDER BY category, id")
  fun getQuestionsWithProgress(bankId: String): Flow<List<QuestionWithProgress>>

  @Query("SELECT * FROM card_progress WHERE questionId = :questionId")
  suspend fun getProgressForQuestion(questionId: String): CardProgressEntity?

  @Query("DELETE FROM questions WHERE bankId = :bankId")
  suspend fun deleteQuestionsInBank(bankId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertQuestions(questions: List<QuestionEntity>)

  /**
   * Replaces a bank's questions with the current bundled copy, so edited questions update and
   * removed ones disappear. Card progress is kept: it's keyed by question id, not linked by FK.
   */
  @Transaction
  suspend fun replaceQuestionsInBank(bankId: String, questions: List<QuestionEntity>) {
    deleteQuestionsInBank(bankId)
    insertQuestions(questions)
  }

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCardProgress(progress: CardProgressEntity)

  @Query("SELECT * FROM exam_attempts WHERE bankId = :bankId ORDER BY timestamp DESC")
  fun getExamAttempts(bankId: String): Flow<List<ExamAttemptEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExamAttempt(attempt: ExamAttemptEntity): Long

  /** [idPrefix] is "<bankId>/"; see [QuestionEntity.id]. */
  @Query("DELETE FROM card_progress WHERE substr(questionId, 1, length(:idPrefix)) = :idPrefix")
  suspend fun clearCardProgress(idPrefix: String)

  @Query("DELETE FROM exam_attempts WHERE bankId = :bankId")
  suspend fun clearExamAttempts(bankId: String)

  @Transaction
  suspend fun clearProgressAndAttempts(bankId: String, idPrefix: String) {
    clearCardProgress(idPrefix)
    clearExamAttempts(bankId)
  }
}
