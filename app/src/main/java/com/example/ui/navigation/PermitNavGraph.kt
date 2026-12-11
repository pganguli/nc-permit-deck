package com.example.ui.navigation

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.HandbookCategory
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MockExamScreen
import com.example.ui.screens.ProgressScreen
import com.example.ui.screens.SignsGuideScreen
import com.example.ui.screens.StudyScreen
import com.example.ui.theme.CarolinaBlue
import com.example.ui.theme.CarolinaBlueContainer
import com.example.ui.theme.TarHeelNavy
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
  val label: String,
  val route: Any,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val TopLevelTabs =
  listOf(
    TopLevelTab("Home", HomeRoute, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    TopLevelTab("Study", StudyRoute, Icons.Filled.Style, Icons.Outlined.Style, "nav_study"),
    TopLevelTab("Mock Test", MockExamRoute, Icons.Filled.Quiz, Icons.Outlined.Quiz, "nav_mock_test"),
    TopLevelTab("Progress", ProgressRoute, Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_progress"),
  )

@Composable
fun PermitAppShell(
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
    studyViewModel.startSessionWithCategory(category)
    navigateToTab(StudyRoute)
  }

  val openOfficialExam: () -> Unit = {
    examViewModel.startOfficialExam()
    navigateToTab(MockExamRoute)
  }

  val openWeakDrill: (HandbookCategory?) -> Unit = { category ->
    examViewModel.startWeakTopicDrill(category = category, timerEnabled = true)
    navigateToTab(MockExamRoute)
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
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label) },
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
        PermitNavHost(
          navController = navController,
          homeViewModel = homeViewModel,
          studyViewModel = studyViewModel,
          examViewModel = examViewModel,
          progressViewModel = progressViewModel,
          onStartStudy = openStudyForCategory,
          onStartOfficialExam = openOfficialExam,
          onStartWeakDrill = openWeakDrill,
          modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
      }
    } else {
      Row(
        modifier =
          Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
      ) {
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
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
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
          PermitNavHost(
            navController = navController,
            homeViewModel = homeViewModel,
            studyViewModel = studyViewModel,
            examViewModel = examViewModel,
            progressViewModel = progressViewModel,
            onStartStudy = openStudyForCategory,
            onStartOfficialExam = openOfficialExam,
            onStartWeakDrill = openWeakDrill,
            modifier = Modifier.fillMaxSize().widthIn(max = 840.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun PermitNavHost(
  navController: androidx.navigation.NavHostController,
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
      HomeScreen(
        uiState = state,
        onStartStudy = onStartStudy,
        onStartOfficialExam = onStartOfficialExam,
        onStartWeakDrill = onStartWeakDrill,
        onOpenSignsGuide = { navController.navigate(SignsGuideRoute) },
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
      )
    }

    composable<MockExamRoute> {
      val state by examViewModel.uiState.collectAsStateWithLifecycle()
      MockExamScreen(
        uiState = state,
        onStartOfficialExam = examViewModel::startOfficialExam,
        onStartWeakDrill = { cat, timer -> examViewModel.startWeakTopicDrill(cat, timer) },
        onSelectAnswer = examViewModel::selectAnswer,
        onNextQuestion = examViewModel::nextQuestion,
        onFinishEarly = examViewModel::finishEarly,
        onToggleMissedFilter = examViewModel::toggleMissedFilter,
        onReturnToLobby = examViewModel::returnToLobby,
      )
    }

    composable<ProgressRoute> {
      val state by progressViewModel.uiState.collectAsStateWithLifecycle()
      ProgressScreen(
        uiState = state,
        onStudyCategory = { cat -> onStartStudy(cat) },
        onDrillCategory = { cat -> onStartWeakDrill(cat) },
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
      SignsGuideScreen(onBack = { navController.popBackStack() })
    }
  }
}
