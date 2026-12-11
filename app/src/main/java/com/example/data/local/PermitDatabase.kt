package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [QuestionEntity::class, CardProgressEntity::class, ExamAttemptEntity::class],
  version = 5,
  exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class PermitDatabase : RoomDatabase() {
  abstract fun permitDao(): PermitDao

  companion object {
    @Volatile private var INSTANCE: PermitDatabase? = null

    /** v2: separate exam accuracy from self-ratings and track when a card was first studied. */
    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "ALTER TABLE card_progress ADD COLUMN firstReviewedAt INTEGER NOT NULL DEFAULT 0"
          )
          db.execSQL("ALTER TABLE card_progress ADD COLUMN examCorrect INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE card_progress ADD COLUMN examIncorrect INTEGER NOT NULL DEFAULT 0")
          // Cards already studied before the upgrade aren't "new"; use their last review time.
          db.execSQL(
            "UPDATE card_progress SET firstReviewedAt = lastReviewedAt " +
              "WHERE repetitions > 0 OR lapses > 0"
          )
        }
      }

    /** v3: FSRS memory state. Existing SM-2 cards are seeded lazily on their next review. */
    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE card_progress ADD COLUMN stability REAL NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE card_progress ADD COLUMN difficulty REAL NOT NULL DEFAULT 0")
        }
      }

    /** v4: record how many questions were answered, so partial tests don't skew readiness. */
    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE exam_attempts ADD COLUMN answeredCount INTEGER NOT NULL DEFAULT 0")
          // Earlier attempts didn't track this; treat them as complete.
          db.execSQL("UPDATE exam_attempts SET answeredCount = totalQuestions")
        }
      }

    /**
     * v5: question banks. Question ids become "<bankId>/<id>" and attempts record their bank, so
     * several banks can share the database. Category ids become lowercase, as defined in the bank.
     */
    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          val legacy = "'$LEGACY_BANK_ID'"
          // The bundled bank is re-inserted on the next launch with the new ids.
          db.execSQL("DELETE FROM questions")
          db.execSQL("ALTER TABLE questions ADD COLUMN bankId TEXT NOT NULL DEFAULT $legacy")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_questions_bankId ON questions (bankId)")
          db.execSQL(
            "UPDATE card_progress SET questionId = $legacy || '/' || questionId " +
              "WHERE instr(questionId, '/') = 0"
          )
          db.execSQL("ALTER TABLE exam_attempts ADD COLUMN bankId TEXT NOT NULL DEFAULT $legacy")
          db.execSQL("CREATE INDEX IF NOT EXISTS index_exam_attempts_bankId ON exam_attempts (bankId)")
          db.execSQL(
            "UPDATE exam_attempts SET weakestCategory = lower(weakestCategory), " +
              "categoryFilter = lower(categoryFilter)"
          )
        }
      }

    fun getInstance(context: Context): PermitDatabase =
      INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                PermitDatabase::class.java,
                "nc_permit_deck.db",
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
              .build()
              .also { INSTANCE = it }
        }
  }
}
