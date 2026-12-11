package com.example.data.local

import androidx.room.TypeConverter
import com.example.model.ExamMode
import com.example.model.HandbookCategory
import com.example.model.TrafficSignType

class Converters {
  @TypeConverter fun fromCategory(value: HandbookCategory): String = value.name

  @TypeConverter fun toCategory(value: String): HandbookCategory = HandbookCategory.valueOf(value)

  @TypeConverter fun fromNullableCategory(value: HandbookCategory?): String? = value?.name

  @TypeConverter
  fun toNullableCategory(value: String?): HandbookCategory? =
    value?.let { runCatching { HandbookCategory.valueOf(it) }.getOrNull() }

  @TypeConverter fun fromSignType(value: TrafficSignType?): String? = value?.name

  @TypeConverter
  fun toSignType(value: String?): TrafficSignType? =
    value?.let { runCatching { TrafficSignType.valueOf(it) }.getOrNull() }

  @TypeConverter fun fromExamMode(value: ExamMode): String = value.name

  @TypeConverter fun toExamMode(value: String): ExamMode = ExamMode.valueOf(value)
}
