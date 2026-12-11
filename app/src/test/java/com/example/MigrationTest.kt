package com.example

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.local.PermitDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Verifies upgrades keep existing progress instead of wiping it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MigrationTest {
  @get:Rule
  val helper =
    MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PermitDatabase::class.java)

  @Test
  fun migrate1To5_preservesProgressAndBackfillsNewColumns() {
    helper.createDatabase(DB, 1).use { db ->
      db.execSQL(
        "INSERT INTO card_progress (questionId, repetitions, intervalDays, easeFactor, dueTimestamp, " +
          "lapses, totalCorrect, totalIncorrect, lastReviewedAt) VALUES ('lic_01', 2, 6.0, 2.5, 999, 0, 2, 0, 500)"
      )
      db.execSQL(
        "INSERT INTO card_progress (questionId, repetitions, intervalDays, easeFactor, dueTimestamp, " +
          "lapses, totalCorrect, totalIncorrect, lastReviewedAt) VALUES ('lic_02', 0, 0.0, 2.5, 0, 0, 1, 0, 700)"
      )
      db.execSQL(
        "INSERT INTO exam_attempts (mode, totalQuestions, correctCount, durationSeconds, timestamp, " +
          "weakestCategory) VALUES ('OFFICIAL_25', 25, 21, 600, 1000, 'ALCOHOL_DWI')"
      )
      db.execSQL(
        "INSERT INTO questions (id, category, handbookSection, flashcardPrompt, flashcardAnswer, " +
          "questionText, optionA, optionB, optionC, optionD, correctIndex, explanation) VALUES " +
          "('lic_01', 'LICENSING_GDL', 's', 'p', 'a', 'q', 'A', 'B', 'C', 'D', 0, 'e')"
      )
    }

    helper
      .runMigrationsAndValidate(
        DB,
        5,
        true,
        PermitDatabase.MIGRATION_1_2,
        PermitDatabase.MIGRATION_2_3,
        PermitDatabase.MIGRATION_3_4,
        PermitDatabase.MIGRATION_4_5,
      )
      .use { db ->
      db.query("SELECT questionId, repetitions, firstReviewedAt, examCorrect FROM card_progress ORDER BY questionId").use { c ->
        c.moveToFirst()
        assertEquals("Progress ids gain the bank prefix", "us-nc/lic_01", c.getString(0))
        assertEquals(2, c.getInt(1))
        assertEquals("Studied cards are not new after upgrade", 500L, c.getLong(2))
        assertEquals(0, c.getInt(3))
        c.moveToNext()
        assertEquals("us-nc/lic_02", c.getString(0))
        assertEquals("Exam-only cards stay new", 0L, c.getLong(2))
      }
      db.query("SELECT stability, difficulty FROM card_progress").use { c ->
        c.moveToFirst()
        assertEquals("FSRS state is seeded lazily on next review", 0.0, c.getDouble(0), 0.0)
      }
      db.query("SELECT answeredCount, bankId, weakestCategory FROM exam_attempts").use { c ->
        c.moveToFirst()
        assertEquals("Legacy attempts count as complete", 25, c.getInt(0))
        assertEquals("us-nc", c.getString(1))
        assertEquals("Category ids match the bank's", "alcohol_dwi", c.getString(2))
      }
      db.query("SELECT COUNT(*) FROM questions").use { c ->
        c.moveToFirst()
        assertEquals("Old questions are dropped and reseeded from the bank", 0, c.getInt(0))
      }
      }
  }

  private companion object {
    const val DB = "migration-test.db"
  }
}
