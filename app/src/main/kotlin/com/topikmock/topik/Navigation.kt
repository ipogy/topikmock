package com.topikmock.topik

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.topikmock.topik.di.AppContainer
import com.topikmock.topik.ui.exam.ExamFlowScreen
import com.topikmock.topik.ui.exam.ExamSessionViewModel
import com.topikmock.topik.ui.exam.ReviewScreenRouteHost
import com.topikmock.topik.ui.history.HistoryScreen
import com.topikmock.topik.ui.history.HistoryViewModel
import com.topikmock.topik.ui.home.HomeScreen
import com.topikmock.topik.ui.home.HomeViewModel
import com.topikmock.topik.ui.settings.SettingsScreen
import com.topikmock.topik.ui.settings.SettingsViewModel

@Composable
fun MainNavigation() {
    val app = LocalContext.current.applicationContext as TopikMockApplication
    val container = app.container
    val backStack = rememberNavBackStack(HomeRoute)
    val popBack: () -> Unit = { backStack.removeLastOrNull() }
    val popToHome: () -> Unit = {
        while (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = popBack,
        entryProvider = entryProvider {
            entry<HomeRoute> {
                HomeRouteEntry(
                    container = container,
                    onOpenSettings = { backStack.add(SettingsRoute) },
                    onOpenHistory = { backStack.add(HistoryRoute) },
                    onOpenSession = { sessionId -> backStack.add(ExamFlowRoute(sessionId)) }
                )
            }
            entry<SettingsRoute> {
                SettingsRouteEntry(container = container, onBack = popBack)
            }
            entry<HistoryRoute> {
                HistoryRouteEntry(
                    container = container,
                    onBack = popBack,
                    onOpenSettings = { backStack.add(SettingsRoute) },
                    onOpenSessionReview = { sessionId -> backStack.add(ReviewRoute(sessionId)) },
                    onStartDrillSession = { sessionId -> backStack.add(ExamFlowRoute(sessionId)) }
                )
            }
            entry<ExamFlowRoute> { key ->
                ExamFlowRouteEntry(
                    container = container,
                    sessionId = key.sessionId,
                    onExitToHome = popToHome,
                    onOpenReview = { sessionId -> backStack.add(ReviewRoute(sessionId)) }
                )
            }
            entry<ReviewRoute> { key ->
                ReviewRouteEntry(
                    container = container,
                    sessionId = key.sessionId,
                    onBack = popBack
                )
            }
        }
    )
}

@Composable
private fun HomeRouteEntry(
    container: AppContainer,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSession: (String) -> Unit
) {
    val vm: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(
            apiKeyProvider = container.apiKeyProvider,
            settingsRepository = container.settingsRepository,
            examRepository = container.examRepository
        )
    )
    LaunchedEffect(Unit) {
        vm.refreshKeyStatus()
    }
    HomeScreen(
        viewModel = vm,
        onOpenSettings = onOpenSettings,
        onOpenHistory = onOpenHistory,
        onOpenSession = onOpenSession
    )
}

@Composable
private fun SettingsRouteEntry(container: AppContainer, onBack: () -> Unit) {
    val vm: SettingsViewModel = viewModel(
        factory = SettingsViewModel.factory(
            apiKeyProvider = container.apiKeyProvider,
            settingsRepository = container.settingsRepository,
            gateway = container.examGateway,
            cacheManager = container.audioCacheManager,
            examNotifier = container.examNotifier
        )
    )
    SettingsScreen(viewModel = vm, onBack = onBack)
}

@Composable
private fun HistoryRouteEntry(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSessionReview: (String) -> Unit,
    onStartDrillSession: (String) -> Unit
) {
    val vm: HistoryViewModel = viewModel(
        factory = HistoryViewModel.factory(
            examRepository = container.examRepository,
            settingsRepository = container.settingsRepository,
            apiKeyProvider = container.apiKeyProvider
        )
    )
    HistoryScreen(
        viewModel = vm,
        onBack = onBack,
        onOpenSettings = onOpenSettings,
        onOpenSessionReview = onOpenSessionReview,
        onStartDrillSession = onStartDrillSession
    )
}

@Composable
private fun ExamFlowRouteEntry(
    container: AppContainer,
    sessionId: String,
    onExitToHome: () -> Unit,
    onOpenReview: (String) -> Unit
) {
    val vm: ExamSessionViewModel = viewModel(
        key = "exam_$sessionId",
        factory = ExamSessionViewModel.factory(
            sessionId = sessionId,
            examRepository = container.examRepository,
            gateway = container.examGateway,
            cacheManager = container.audioCacheManager,
            settingsRepository = container.settingsRepository,
            audioControllerFactory = container::createAudioController,
            examNotifier = container.examNotifier,
            generationManager = container.examGenerationManager
        )
    )
    ExamFlowScreen(
        viewModel = vm,
        onExitToHome = onExitToHome,
        onOpenReview = onOpenReview
    )
}

@Composable
private fun ReviewRouteEntry(container: AppContainer, sessionId: String, onBack: () -> Unit) {
    val vm: ExamSessionViewModel = viewModel(
        key = "review_$sessionId",
        factory = ExamSessionViewModel.factory(
            sessionId = sessionId,
            examRepository = container.examRepository,
            gateway = container.examGateway,
            cacheManager = container.audioCacheManager,
            settingsRepository = container.settingsRepository,
            audioControllerFactory = container::createAudioController,
            examNotifier = container.examNotifier,
            generationManager = container.examGenerationManager
        )
    )
    ReviewScreenRouteHost(viewModel = vm, onBack = onBack)
}
