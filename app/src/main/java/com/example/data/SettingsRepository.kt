package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Learner preferences. Backed by an in-memory store in tests. */
interface SettingsStore {
  /** Local midnight of the learner's scheduled DMV test day, or null if not set. */
  val testDateMillis: StateFlow<Long?>

  fun setTestDate(millis: Long?)
}

class InMemorySettingsStore(initialTestDate: Long? = null) : SettingsStore {
  private val _testDate = MutableStateFlow(initialTestDate)
  override val testDateMillis: StateFlow<Long?> = _testDate.asStateFlow()

  override fun setTestDate(millis: Long?) {
    _testDate.value = millis
  }
}

class SharedPrefsSettingsStore(context: Context) : SettingsStore {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

  private val _testDate = MutableStateFlow(prefs.readTestDate())
  override val testDateMillis: StateFlow<Long?> = _testDate.asStateFlow()

  override fun setTestDate(millis: Long?) {
    prefs.edit { if (millis == null) remove(KEY_TEST_DATE) else putLong(KEY_TEST_DATE, millis) }
    _testDate.value = millis
  }

  private fun SharedPreferences.readTestDate(): Long? =
    if (contains(KEY_TEST_DATE)) getLong(KEY_TEST_DATE, 0L) else null

  private companion object {
    const val KEY_TEST_DATE = "test_date_millis"
  }
}
