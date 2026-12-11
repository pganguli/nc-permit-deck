package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import android.content.Intent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.bank.QuestionBank
import com.example.model.HandbookCategory
import com.example.ui.screens.ExamActions
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MockExamScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.SignsGuideScreen
import com.example.ui.screens.StudyScreen
import com.example.ui.theme.CarolinaBlueContainer
import com.example.ui.theme.TarHeelNavy
import com.example.ui.viewmodel.AnkiExportState
import com.example.ui.viewmodel.ExamPhase
import com.example.ui.viewmodel.ExamViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.ProgressViewModel
import com.example.ui.viewmodel.StudyViewModel
import kotlinx.serialization.Serializable

@Serializable object HomeRoute

@Serializable object StudyRoute

@Serializable object MockExamRoute

@Serializable object ProgressRoute

@Serializable object SignsGuideRoute

private data class TopLevelTab(
  @StringRes val label: Int,
  val route: Any,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val TopLevelTabs =
  listOf(
    TopLevelTab(R.string.nav_home, HomeRoute, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    TopLevelTab(R.string.nav_study, StudyRoute, Icons.Filled.Style, Icons.Outlined.Style, "nav_study"),
    TopLevelTab(R.string.nav_test, MockExamRoute, Icons.Filled.Quiz, Icons.Outlined.Quiz, "nav_mock_test"),
    TopLevelTab(R.string.nav_progress, ProgressRoute, Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_progress"),
  )

@Composable
fun PermitAppShell(
  bank: QuestionBank,
  homeViewModel: HomeViewModel,
  studyViewModel: StudyViewModel,
  examViewModel: ExamViewModel,
  progressViewModel: ProgressViewModel,
) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = backStackEntry?.destination
  val showChrome = currentDest?.hasRoute(SignsGuideRoute::class) != true

  val navigateToTab: (Any) -> Unit = { route ->
    if (route == StudyRoute) {
      studyViewModel.refreshIfSessionComplete()
    }
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  val openStudyForCategory: (HandbookCategory?) -> Unit = { category ->
    studyViewModel.selectCategory(category)
    navigateToTab(StudyRoute)
  }

  // Starting from Home/Progress never discards a test that's already underway; the user is taken
  // back to it instead.
  val openOfficialExam: () -> Unit = {
    if (!examViewModel.isInProgress) examViewModel.startOfficialExam()
    navigateToTab(MockExamRoute)
  }

  val openWeakDrill: (HandbookCategory?) -> Unit = { category ->
    if (!examViewModel.isInProgress) {
      examViewModel.startWeakTopicDrill(category = category?.id, timerEnabled = true)
    }
    navigateToTab(MockExamRoute)
  }

  val navHost: @Composable (Modifier) -> Unit = { modifier ->
    PermitNavHost(
      navController = navController,
      bank = bank,
      homeViewModel = homeViewModel,
      studyViewModel = studyViewModel,
      examViewModel = examViewModel,
      progressViewModel = progressViewModel,
      onStartStudy = openStudyForCategory,
      onStartOfficialExam = openOfficialExam,
      onStartWeakDrill = openWeakDrill,
      modifier = modifier,
    )
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isCompact = maxWidth < 600.dp

    if (isCompact) {
      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
          if (showChrome) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              tonalElevation = 2.dp,
            ) {
              TopLevelTabs.forEach { tab ->
                val selected = currentDest?.hasRoute(tab.route::class) == true
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateToTab(tab.route) },
                  icon = { TabIcon(tab, selected) },
                  label = { Text(stringResource(tab.label)) },
                  modifier = Modifier.testTag(tab.testTag),
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = TarHeelNavy,
                      selectedTextColor = TarHeelNavy,
                      indicatorColor = CarolinaBlueContainer,
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        navHost(Modifier.fillMaxSize().padding(innerPadding))
      }
    } else {
      Row(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        if (showChrome) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxHeight(),
          ) {
            TopLevelTabs.forEach { tab ->
              val selected = currentDest?.hasRoute(tab.route::class) == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateToTab(tab.route) },
                icon = { TabIcon(tab, selected) },
                label = { Text(stringResource(tab.label)) },
                modifier = Modifier.testTag(tab.testTag),
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = TarHeelNavy,
                    selectedTextColor = TarHeelNavy,
                    indicatorColor = CarolinaBlueContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
              )
            }
          }
        }
        Box(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          contentAlignment = Alignment.TopCenter,
        ) {
          navHost(Modifier.fillMaxSize().widthIn(max = 840.dp))
        }
      }
    }
  }
}

@Composable
private fun TabIcon(tab: TopLevelTab, selected: Boolean) {
  Icon(
    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
    contentDescription = null, // the visible label already names the tab
  )
}

@Composable
private fun PermitNavHost(
  navController: NavHostController,
  bank: QuestionBank,
  homeViewModel: HomeViewModel,
  studyViewModel: StudyViewModel,
  examViewModel: ExamViewModel,
  progressViewModel: ProgressViewModel,
  onStartStudy: (HandbookCategory?) -> Unit,
  onStartOfficialExam: () -> Unit,
  onStartWeakDrill: (HandbookCategory?) -> Unit,
  modifier: Modifier = Modifier,
) {
  NavHost(
    navController = navController,
    startDestination = HomeRoute,
    modifier = modifier,
  ) {
    composable<HomeRoute> {
      val state by homeViewModel.uiState.collectAsStateWithLifecycle()
      val examState by examViewModel.uiState.collectAsStateWithLifecycle()
      HomeScreen(
        uiState = state,
        examInProgress = examState.phase == ExamPhase.IN_PROGRESS,
        onStartStudy = onStartStudy,
        onStartOfficialExam = onStartOfficialExam,
        onResumeExam = onStartOfficialExam,
        onStartWeakDrill = onStartWeakDrill,
        onOpenSignsGuide = { navController.navigate(SignsGuideRoute) },
        onSetTestDate = homeViewModel::setTestDate,
      )
    }

    composable<StudyRoute> {
      val state by studyViewModel.uiState.collectAsStateWithLifecycle()
      StudyScreen(
        uiState = state,
        onSelectCategory = studyViewModel::selectCategory,
        onFlipCard = studyViewModel::flipCard,
        onRateCard = studyViewModel::rateCard,
        onStudyAhead = studyViewModel::studyAllAhead,
        onLearnMoreNew = studyViewModel::learnMoreNewCards,
      )
    }

    composable<MockExamRoute> {
      val state by examViewModel.uiState.collectAsStateWithLifecycle()
      val actions = remember(examViewModel) {
        ExamActions(
          onStartOfficialExam = examViewModel::startOfficialExam,
          onStartSignsTest = examViewModel::startSignsTest,
          onStartWeakDrill = { cat, timer -> examViewModel.startWeakTopicDrill(cat, timer) },
          onSelectAnswer = examViewModel::selectAnswer,
          onNextQuestion = examViewModel::nextQuestion,
          onPreviousQuestion = examViewModel::previousQuestion,
          onGoToQuestion = examViewModel::goToQuestion,
          onToggleFlag = examViewModel::toggleFlag,
          onSubmit = examViewModel::finishEarly,
          onAbandon = examViewModel::abandonExam,
          onToggleMissedFilter = examViewModel::toggleMissedFilter,
          onReturnToLobby = examViewModel::returnToLobby,
        )
      }
      MockExamScreen(uiState = state, actions = actions, bank = bank)
    }

    composable<ProgressRoute> {
      val state by progressViewModel.uiState.collectAsStateWithLifecycle()
      val exportState by progressViewModel.exportState.collectAsStateWithLifecycle()
      val context = LocalContext.current
      val shareTitle = stringResource(R.string.progress_export_share)
      LaunchedEffect(exportState) {
        val ready = exportState as? AnkiExportState.Ready ?: return@LaunchedEffect
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", ready.file)
        val send =
          Intent(Intent.ACTION_SEND)
            .setType("application/apkg")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, shareTitle))
        progressViewModel.consumeExport()
      }
      ProgressScreen(
        uiState = state,
        exportState = exportState,
        onExportToAnki = progressViewModel::exportToAnki,
        onStudyCategory = onStartStudy,
        onDrillCategory = onStartWeakDrill,
        onResetProgress = {
          progressViewModel.resetAllProgress(
            beforeClear = {
              studyViewModel.cancelPendingPersistAndWait()
              examViewModel.cancelPendingPersistAndWait()
            },
            onCompleted = { studyViewModel.selectCategory(null) },
          )
        },
      )
    }

    composable<SignsGuideRoute> {
      SignsGuideScreen(
        signs = bank.signTexts,
        keyFacts = bank.keyFacts,
        onBack = { navController.popBackStack() },
      )
    }
  }
}
