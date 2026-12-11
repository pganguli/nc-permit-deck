package com.example.data

import com.example.data.local.CardProgressEntity
import com.example.data.local.ExamAttemptEntity
import com.example.data.local.PermitDao
import com.example.data.local.QuestionWithProgress
import com.example.domain.FsrsScheduler
import com.example.model.AnkiRating
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PermitRepository(private val dao: PermitDao) {

  private val seedMutex = Mutex()
  /** Serializes read-modify-write cycles on card progress so concurrent updates aren't lost. */
  private val progressMutex = Mutex()
  @Volatile private var hasSeeded = false

  val questionsWithProgress: Flow<List<QuestionWithProgress>> = dao.getAllQuestionsWithProgress()

  val examAttempts: Flow<List<ExamAttemptEntity>> = dao.getAllExamAttempts()

  /**
   * Upserts the bundled question bank once per process. Using REPLACE means edits to the seed data
   * ship with app updates without touching the separate card_progress table.
   */
  suspend fun ensureSeeded() {
    if (hasSeeded) return
    seedMutex.withLock {
      if (!hasSeeded) {
        dao.insertQuestions(NcHandbookSeedData.allQuestions)
        hasSeeded = true
      }
    }
  }

  suspend fun recordAnkiReview(
    questionId: String,
    rating: AnkiRating,
    nowMillis: Long = System.currentTimeMillis(),
    capDueAtMillis: Long? = null,
  ) {
    progressMutex.withLock {
      val existing = dao.getProgressForQuestion(questionId)
      dao.upsertCardProgress(
        FsrsScheduler.schedule(existing, questionId, rating, nowMillis, capDueAtMillis)
      )
    }
  }

  suspend fun recordExamAnswerResult(
    questionId: String,
    isCorrect: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    progressMutex.withLock {
      val existing =
        dao.getProgressForQuestion(questionId) ?: CardProgressEntity(questionId = questionId)
      val updated =
        if (isCorrect && existing.firstReviewedAt > 0L) {
          // Already a studied flashcard: a correct answer is a successful recall for FSRS, so the
          // memory model (which depends on time since the last review) stays consistent.
          FsrsScheduler.schedule(existing, questionId, AnkiRating.GOOD, nowMillis)
            .copy(examCorrect = existing.examCorrect + 1)
        } else if (isCorrect) {
          existing.copy(
            totalCorrect = existing.totalCorrect + 1,
            examCorrect = existing.examCorrect + 1,
            lastReviewedAt = nowMillis,
          )
        } else {
          // A miss is a lapse in FSRS terms: weaken the memory and make the card due now so
          // the concept resurfaces in Study.
          FsrsScheduler.applyExamMiss(existing, nowMillis)
            .copy(
              totalIncorrect = existing.totalIncorrect + 1,
              examIncorrect = existing.examIncorrect + 1,
            )
        }
      dao.upsertCardProgress(updated)
    }
  }

  suspend fun saveExamAttempt(attempt: ExamAttemptEntity) {
    progressMutex.withLock { dao.insertExamAttempt(attempt) }
  }

  suspend fun resetAllProgress() {
    progressMutex.withLock { dao.clearAllProgressAndAttempts() }
  }
}
