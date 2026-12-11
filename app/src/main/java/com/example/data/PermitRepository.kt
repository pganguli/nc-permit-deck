package com.example.data

import com.example.data.local.CardProgressEntity
import com.example.data.local.ExamAttemptEntity
import com.example.data.local.PermitDao
import com.example.data.local.QuestionWithProgress
import com.example.domain.SM2Scheduler
import com.example.model.AnkiRating
import com.example.model.CategoryMastery
import com.example.model.HandbookCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

class PermitRepository(private val dao: PermitDao) {

  private val seedMutex = Mutex()
  private val progressMutex = Mutex()
  @Volatile private var hasSeeded = false

  val questionsWithProgress: Flow<List<QuestionWithProgress>> = dao.getAllQuestionsWithProgress()

  val examAttempts: Flow<List<ExamAttemptEntity>> = dao.getAllExamAttempts()

  fun categoryMasteries(
    nowMillisProvider: () -> Long = { System.currentTimeMillis() },
  ): Flow<List<CategoryMastery>> {
    return questionsWithProgress.map { items ->
      computeCategoryMasteries(items, nowMillisProvider())
    }
  }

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
  ) {
    progressMutex.withLock {
      val existing = dao.getProgressForQuestion(questionId)
      val updated = SM2Scheduler.schedule(existing, questionId, rating, nowMillis)
      dao.upsertCardProgress(updated)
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
        if (isCorrect) {
          existing.copy(
            totalCorrect = existing.totalCorrect + 1,
            lastReviewedAt = nowMillis,
          )
        } else {
          // Make missed exam questions due immediately in Anki so weak concepts surface right away
          existing.copy(
            repetitions = 0,
            intervalDays = 0.0,
            lapses = existing.lapses + 1,
            totalIncorrect = existing.totalIncorrect + 1,
            dueTimestamp = nowMillis,
            lastReviewedAt = nowMillis,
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

  companion object {
    fun computeCategoryMasteries(
      items: List<QuestionWithProgress>,
      nowMillis: Long = System.currentTimeMillis(),
    ): List<CategoryMastery> {
      val grouped = items.groupBy { it.question.category }
      return HandbookCategory.entries.map { category ->
        val list = grouped[category].orEmpty()
        val total = list.size
        val reviewed = list.count { (it.progress?.lastReviewedAt ?: 0L) > 0L }
        val mastered =
          list.count {
            val p = it.progress
            p != null && p.repetitions >= 2 && p.intervalDays >= 3.0 && p.totalIncorrect <= p.totalCorrect
          }
        val due =
          list.count {
            val p = it.progress
            p == null || p.dueTimestamp <= nowMillis
          }
        val totalCorrect = list.sumOf { it.progress?.totalCorrect ?: 0 }
        val totalIncorrect = list.sumOf { it.progress?.totalIncorrect ?: 0 }
        val attempts = totalCorrect + totalIncorrect
        val accuracyPct = if (attempts > 0) ((totalCorrect * 100.0) / attempts).roundToInt() else null

        val masteryPct =
          if (total == 0) 0
          else {
            val weighted =
              list.sumOf { item ->
                val p = item.progress
                when {
                  p == null || p.lastReviewedAt == 0L -> 0.0
                  p.repetitions >= 2 && p.intervalDays >= 3.0 && p.totalIncorrect <= p.totalCorrect -> 1.0
                  p.totalCorrect > p.totalIncorrect -> 0.6
                  else -> 0.2
                }
              }
            ((weighted / total) * 100.0).roundToInt().coerceIn(0, 100)
          }

        val unremediatedLapses =
          list.count { item ->
            val p = item.progress
            p != null && p.lapses > 0 && p.repetitions < 2
          }

        val needsAttention =
          (accuracyPct != null && accuracyPct < 75) ||
            (reviewed > 0 && masteryPct < 50) ||
            unremediatedLapses >= 2

        CategoryMastery(
          category = category,
          totalCards = total,
          reviewedCards = reviewed,
          masteredCards = mastered,
          dueCards = due,
          totalCorrect = totalCorrect,
          totalIncorrect = totalIncorrect,
          masteryPct = masteryPct,
          accuracyPct = accuracyPct,
          needsAttention = needsAttention,
        )
      }
    }
  }
}
