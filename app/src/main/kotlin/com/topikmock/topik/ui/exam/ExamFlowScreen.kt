package com.topikmock.topik.ui.exam

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage

@Composable
fun ExamFlowScreen(viewModel: ExamSessionViewModel, onExitToHome: () -> Unit, onOpenReview: (String) -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val session = uiState.session
    val isExamActive = session != null && session.stage != ExamStage.COMPLETED

    KeepScreenOnEffect(keepScreenOn = isExamActive)
    BackHandler(enabled = isExamActive) {
        viewModel.setExitDialogVisible(true)
    }

    ExamStageContent(
        session = session,
        uiState = uiState,
        viewModel = viewModel,
        onExitToHome = onExitToHome,
        onOpenReview = onOpenReview
    )

    if (uiState.showExitDialog) {
        ExitConfirmationDialog(
            onConfirm = {
                viewModel.setExitDialogVisible(false)
                viewModel.pauseAndExit(onExitToHome)
            },
            onDismiss = { viewModel.setExitDialogVisible(false) }
        )
    }
}

@Composable
private fun KeepScreenOnEffect(keepScreenOn: Boolean) {
    val context = LocalContext.current
    DisposableEffect(keepScreenOn) {
        val window = (context as? Activity)?.window
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

private enum class ExamStageView {
    LOADING,
    LOADING_READING,
    BRIDGE,
    LISTENING,
    READING,
    WRITING,
    RESULT
}

private fun resolveStageView(session: ExamSessionState?, pendingStartStage: ExamStage?): ExamStageView =
    when (session?.stage) {
        null, ExamStage.GENERATING_L_U1 -> ExamStageView.LOADING
        ExamStage.LISTENING_BRIDGE, ExamStage.GENERATING_L_U2 -> ExamStageView.BRIDGE
        ExamStage.GENERATING_R_U1 -> ExamStageView.LOADING_READING
        ExamStage.GENERATING_R_U2 -> if (session.readingUnit1.isEmpty() || pendingStartStage == ExamStage.READING_U1) {
            ExamStageView.LOADING_READING
        } else {
            ExamStageView.BRIDGE
        }
        ExamStage.LISTENING_U1 -> ExamStageView.LISTENING
        ExamStage.LISTENING_U2 -> if (pendingStartStage == ExamStage.READING_U1) {
            ExamStageView.LOADING_READING
        } else {
            ExamStageView.LISTENING
        }
        ExamStage.READING_U1, ExamStage.READING_U2 -> ExamStageView.READING
        ExamStage.GENERATING_WRITING, ExamStage.WRITING, ExamStage.GRADING_WRITING -> ExamStageView.WRITING
        ExamStage.COMPLETED -> ExamStageView.RESULT
    }

@Composable
private fun ExamStageContent(
    session: ExamSessionState?,
    uiState: ExamUiState,
    viewModel: ExamSessionViewModel,
    onExitToHome: () -> Unit,
    onOpenReview: (String) -> Unit
) {
    when (val view = resolveStageView(session, uiState.pendingStartStage)) {
        ExamStageView.LOADING, ExamStageView.LOADING_READING -> GenerationLoadingScreen(
            progress = uiState.progress,
            isReadyToStart = uiState.pendingStartStage != null,
            startLabel = if (view == ExamStageView.LOADING_READING) "リーディングをスタート" else "スタート",
            errorMessage = uiState.errorMessage,
            onStart = viewModel::confirmStartUnit,
            onRetry = viewModel::retryGeneration,
            onCancel = { viewModel.cancelGenerationAndExit(onExitToHome) },
            onBack = { viewModel.pauseAndExit(onExitToHome) }
        )
        ExamStageView.BRIDGE -> session?.let {
            CatBridgeScreen(
                session = it,
                progress = uiState.progress,
                isReadyToStart = uiState.pendingStartStage != null,
                errorMessage = uiState.errorMessage,
                onStart = viewModel::confirmStartUnit,
                onRetry = viewModel::retryGeneration
            )
        }
        ExamStageView.LISTENING -> session?.let {
            ListeningExamScreen(
                session = it,
                audioState = uiState.audioState,
                onSelectAnswer = viewModel::selectAnswer,
                onNextStep = viewModel::skipToNextListeningItem,
                onPauseClick = { viewModel.setExitDialogVisible(true) }
            )
        }
        ExamStageView.READING -> session?.let {
            ReadingStageHost(it, uiState, viewModel)
        }
        ExamStageView.WRITING -> session?.let {
            WritingExamScreen(
                session = it,
                errorMessage = uiState.errorMessage,
                onAnswerChange = viewModel::updateWritingAnswer,
                onSubmit = viewModel::submitWriting,
                onRetry = viewModel::retryGeneration,
                onPauseClick = { viewModel.setExitDialogVisible(true) }
            )
        }
        ExamStageView.RESULT -> session?.let {
            ExamResultScreen(
                session = it,
                onOpenReview = { onOpenReview(it.sessionId) },
                onGoHome = onExitToHome
            )
        }
    }
}

@Composable
private fun ReadingStageHost(session: ExamSessionState, uiState: ExamUiState, viewModel: ExamSessionViewModel) {
    ReadingExamScreen(
        session = session,
        showQuestionGrid = uiState.showQuestionGrid,
        onSelectAnswer = viewModel::selectAnswer,
        onToggleEliminate = viewModel::toggleEliminate,
        onToggleFlag = viewModel::toggleFlag,
        onMoveIndex = viewModel::moveReadingIndex,
        onOpenGrid = { viewModel.setQuestionGridVisible(true) },
        onCloseGrid = { viewModel.setQuestionGridVisible(false) },
        onSubmitUnit = viewModel::submitReadingUnit,
        onPauseClick = { viewModel.setExitDialogVisible(true) }
    )
}

@Composable
private fun ExitConfirmationDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("模試を中断しますか？") },
        text = { Text("現在の解答状況と残り時間は自動保存され、あとでホーム画面から再開できます。") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("保存して中断") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("受験を続ける") }
        }
    )
}

@Composable
fun ReviewScreenRouteHost(viewModel: ExamSessionViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val session = uiState.session ?: return
    ReviewDetailScreen(
        session = session,
        filter = uiState.reviewFilter,
        reviewIndex = uiState.reviewIndex,
        audioState = uiState.audioState,
        isRegenerating = uiState.isRegeneratingSet,
        errorMessage = uiState.errorMessage,
        onBack = onBack,
        onSelectFilter = viewModel::setReviewFilter,
        onMoveReviewIndex = viewModel::moveReviewIndex,
        onPlayAudio = viewModel::playReviewAudio,
        onCycleSpeed = viewModel::cycleReviewSpeed,
        onToggleLoop = viewModel::toggleReviewLoop,
        onRegenerateSet = viewModel::regenerateQuestionSet,
        onRegradeWriting = viewModel::regradeWritingTask
    )
}
