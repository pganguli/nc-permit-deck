package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.PermitRepository
import com.example.data.local.PermitDatabase
import com.example.ui.navigation.PermitAppShell
import com.example.ui.theme.NcPermitTheme
import com.example.ui.viewmodel.ExamViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.PermitViewModelFactory
import com.example.ui.viewmodel.ProgressViewModel
import com.example.ui.viewmodel.StudyViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
    )

    val database = PermitDatabase.getInstance(applicationContext)
    val repository = PermitRepository(database.permitDao())
    val factory = PermitViewModelFactory(repository)

    setContent {
      NcPermitTheme(darkTheme = false) {
        val homeViewModel: HomeViewModel = viewModel(factory = factory)
        val studyViewModel: StudyViewModel = viewModel(factory = factory)
        val examViewModel: ExamViewModel = viewModel(factory = factory)
        val progressViewModel: ProgressViewModel = viewModel(factory = factory)

        PermitAppShell(
          homeViewModel = homeViewModel,
          studyViewModel = studyViewModel,
          examViewModel = examViewModel,
          progressViewModel = progressViewModel,
        )
      }
    }
  }
}
