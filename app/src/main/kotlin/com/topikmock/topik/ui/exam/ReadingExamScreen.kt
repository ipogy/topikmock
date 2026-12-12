package com.topikmock.topik.ui.exam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.R
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.UserAnswerRecord
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopBarIconButton
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

private object ReadingThresholds {
    const val LOW_TIME_SECONDS = 180
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReadingExamScreen(
    session: ExamSessionState,
    showQuestionGrid: Boolean,
    onSelectAnswer: (String, Int) -> Unit,
    onToggleEliminate: (String, Int) -> Unit,
    onToggleFlag: (String) -> Unit,
    onMoveIndex: (Int) -> Unit,
    onOpenGrid: () -> Unit,
    onCloseGrid: () -> Unit,
    onSubmitUnit: () -> Unit,
    onPauseClick: () -> Unit
) {
    val unitQuestions = session.currentUnitQuestions()
    val currentIdx = session.currentReadingIndexInUnit.coerceIn(0, (unitQuestions.size - 1).coerceAtLeast(0))
    val currentQ = unitQuestions.getOrNull(currentIdx) ?: return
    val answerRecord = session.answers[currentQ.questionId] ?: UserAnswerRecord()
    val timerText = "%02d:%02d".format(session.readingRemainingSeconds / 60, session.readingRemainingSeconds % 60)
    val isLowTime = session.readingRemainingSeconds <= ReadingThresholds.LOW_TIME_SECONDS
    val unitTitle = if (session.stage == ExamStage.READING_U1) "Reading · 前半" else "Reading · 後半"

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            ReadingTopBar(
                unitTitle = unitTitle,
                partLabel = currentQ.part.labelJa,
                timerText = timerText,
                isLowTime = isLowTime,
                isFlagged = answerRecord.isFlagged,
                onToggleFlag = { onToggleFlag(currentQ.questionId) },
                onOpenGrid = onOpenGrid,
                onPauseClick = onPauseClick
            )
        },
        bottomBar = {
            ReadingBottomBar(
                currentIdx = currentIdx,
                isLast = currentIdx == unitQuestions.lastIndex,
                onMoveIndex = onMoveIndex,
                onOpenGrid = onOpenGrid
            )
        }
    ) { innerPadding ->
        ReadingScrollContent(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            currentIdx = currentIdx,
            totalCount = unitQuestions.size,
            currentQ = currentQ,
            answerRecord = answerRecord,
            onSelectAnswer = onSelectAnswer,
            onToggleEliminate = onToggleEliminate
        )
    }

    if (showQuestionGrid) {
        ModalBottomSheet(onDismissRequest = onCloseGrid, containerColor = AppColors.Background) {
            QuestionGridSheetContent(
                session = session,
                timerText = timerText,
                unitQuestions = unitQuestions,
                currentIdx = currentIdx,
                onJump = onMoveIndex,
                onClose = onCloseGrid,
                onSubmit = onSubmitUnit
            )
        }
    }
}

@Composable
private fun ReadingTopBar(
    unitTitle: String,
    partLabel: String,
    timerText: String,
    isLowTime: Boolean,
    isFlagged: Boolean,
    onToggleFlag: () -> Unit,
    onOpenGrid: () -> Unit,
    onPauseClick: () -> Unit
) {
    TopikMockTopBar(
        title = unitTitle,
        subtitle = partLabel,
        actions = {
            StatusPill(
                text = timerText,
                containerColor = if (isLowTime) AppColors.RoseBg else AppColors.AmberBg,
                contentColor = if (isLowTime) AppColors.Rose else AppColors.Amber,
                borderColor = if (isLowTime) AppColors.RoseBorder else AppColors.AmberBorder,
                icon = ImageVector.vectorResource(R.drawable.ic_schedule),
                useMonospace = true
            )
            TopBarIconButton(
                icon = ImageVector.vectorResource(R.drawable.ic_flag),
                contentDescription = stringResource(R.string.cd_flag),
                onClick = onToggleFlag,
                tint = if (isFlagged) AppColors.Amber else AppColors.TextMuted,
                containerColor = if (isFlagged) AppColors.AmberBg else AppColors.Surface,
                borderColor = if (isFlagged) AppColors.AmberBorder else AppColors.Border
            )
            TopBarIconButton(
                icon = ImageVector.vectorResource(R.drawable.ic_grid_view),
                contentDescription = stringResource(R.string.cd_grid),
                onClick = onOpenGrid
            )
            TopBarIconButton(
                icon = ImageVector.vectorResource(R.drawable.ic_pause),
                contentDescription = stringResource(R.string.cd_pause),
                onClick = onPauseClick
            )
        }
    )
}

@Composable
private fun ReadingBottomBar(currentIdx: Int, isLast: Boolean, onMoveIndex: (Int) -> Unit, onOpenGrid: () -> Unit) {
    Surface(color = AppColors.Surface) {
        Column {
            HorizontalDivider(color = AppColors.Border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onMoveIndex(currentIdx - 1) },
                    enabled = currentIdx > 0,
                    modifier = Modifier
                        .height(48.dp)
                        .weight(0.36f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("前へ", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { if (isLast) onOpenGrid() else onMoveIndex(currentIdx + 1) },
                    modifier = Modifier
                        .height(48.dp)
                        .weight(0.64f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) {
                    Text(if (isLast) "一覧・提出へ" else "次の問題 (Q${currentIdx + 2})", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.size(6.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadingScrollContent(
    modifier: Modifier,
    currentIdx: Int,
    totalCount: Int,
    currentQ: ExamQuestion,
    answerRecord: UserAnswerRecord,
    onSelectAnswer: (String, Int) -> Unit,
    onToggleEliminate: (String, Int) -> Unit
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Q ${currentIdx + 1} / $totalCount",
                fontSize = 13.sp,
                color = AppColors.PrimaryDark,
                style = TabularNumberStyle
            )
            Text("時間繰り越しなし · この範囲内は見直し可", fontSize = 12.sp, color = AppColors.TextMuted)
        }
        LinearProgressIndicator(
            progress = { (currentIdx + 1).toFloat() / totalCount.coerceAtLeast(1) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = AppColors.Primary,
            trackColor = AppColors.SurfaceAlt
        )
        if (currentQ.passages.isNotEmpty()) {
            PassageViewerCard(question = currentQ)
        }
        ReadingQuestionCard(
            question = currentQ,
            displayNo = currentIdx + 1,
            answerRecord = answerRecord,
            onSelect = { optIdx -> onSelectAnswer(currentQ.questionId, optIdx) },
            onToggleEliminate = { optIdx -> onToggleEliminate(currentQ.questionId, optIdx) }
        )
    }
}
