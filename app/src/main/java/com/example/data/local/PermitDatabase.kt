package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
  entities = [QuestionEntity::class, CardProgressEntity::class, ExamAttemptEntity::class],
  version = 1,
  exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class PermitDatabase : RoomDatabase() {
  abstract fun permitDao(): PermitDao

  companion object {
    @Volatile private var INSTANCE: PermitDatabase? = null

    fun getInstance(context: Context): PermitDatabase {
      return INSTANCE
        ?: synchronized(this) {
          val instance =
            Room.databaseBuilder(
                context.applicationContext,
                PermitDatabase::class.java,
                "nc_permit_deck.db",
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
          INSTANCE = instance
          instance
        }
    }
  }
}
