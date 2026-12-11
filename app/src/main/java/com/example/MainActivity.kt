package com.example

import android.os.Bundle
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.PermitRepository
import com.example.data.SharedPrefsSettingsStore
import com.example.data.bank.QuestionBanks
import com.example.data.local.PermitDatabase
import com.example.ui.navigation.PermitAppShell
import com.example.ui.theme.NcPermitTheme
import com.example.ui.viewmodel.ExamViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.permitViewModelFactory
import com.example.ui.viewmodel.ProgressViewModel
import com.example.ui.viewmodel.StudyViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Default edge-to-edge styling picks light or dark system-bar icons from the system theme.
    enableEdgeToEdge()

    val database = PermitDatabase.getInstance(applicationContext)
    val bank = QuestionBanks.load(applicationContext)
    val repository = PermitRepository(database.permitDao(), bank)
    val factory =
      permitViewModelFactory(
        repository = repository,
        settings = SharedPrefsSettingsStore(applicationContext),
        exportDir = File(cacheDir, "exports"),
      )

    setContent {
      NcPermitTheme {
        PermitAppShell(
          bank = bank,
          homeViewModel = viewModel<HomeViewModel>(factory = factory),
          studyViewModel = viewModel<StudyViewModel>(factory = factory),
          examViewModel = viewModel<ExamViewModel>(factory = factory),
          progressViewModel = viewModel<ProgressViewModel>(factory = factory),
        )
      }
    }
  }
}
