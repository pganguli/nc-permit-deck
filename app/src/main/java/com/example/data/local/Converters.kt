package com.example.data.local

import androidx.room.TypeConverter
import com.example.model.ExamMode
import com.example.model.TrafficSignType

class Converters {
  @TypeConverter fun fromSignType(value: TrafficSignType?): String? = value?.name

  @TypeConverter
  fun toSignType(value: String?): TrafficSignType? =
    value?.let { runCatching { TrafficSignType.valueOf(it) }.getOrNull() }

  @TypeConverter fun fromExamMode(value: ExamMode): String = value.name

  @TypeConverter fun toExamMode(value: String): ExamMode = ExamMode.valueOf(value)
}
