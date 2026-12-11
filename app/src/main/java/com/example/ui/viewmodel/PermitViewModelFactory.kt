package com.example.ui.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.PermitRepository
import com.example.data.SettingsStore
import java.io.File

fun permitViewModelFactory(
  repository: PermitRepository,
  settings: SettingsStore,
  exportDir: File,
): ViewModelProvider.Factory =
  viewModelFactory {
    initializer { HomeViewModel(repository, settings) }
    initializer { StudyViewModel(repository, settings) }
    initializer { ExamViewModel(repository) }
    initializer { ProgressViewModel(repository, exportDir = exportDir) }
  }
