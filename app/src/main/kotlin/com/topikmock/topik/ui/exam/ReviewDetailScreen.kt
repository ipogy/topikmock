package com.topikmock.topik.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.R
import com.topikmock.topik.audio.AudioPlaybackUiState
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.ui.components.GraphicTableCard
import com.topikmock.topik.ui.components.TopBarIconButton
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors

@Composable
internal fun ReviewDetailScreen(
    session: ExamSessionState,
    filter: ReviewFilter,
    reviewIndex: Int,
    audioState: AudioPlaybackUiState,
    isRegenerating: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onSelectFilter: (ReviewFilter) -> Unit,
    onMoveReviewIndex: (Int) -> Unit,
    onPlayAudio: (ExamQuestion) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleLoop: () -> Unit,
    onRegenerateSet: (ExamQuestion) -> Unit,
    onRegradeWriting: (String) -> Unit = {}
) {
    val allQuestions = session.allQuestions()
    val effectiveFilter = if (allQuestions.isEmpty() && session.writingTasks.isNotEmpty()) {
        ReviewFilter.WRITING_ONLY
    } else {
        filter
    }
    val filtered = filterReviewQuestions(allQuestions, session, effectiveFilter)
    val safeIdx = reviewIndex.coerceIn(0, (filtered.size - 1).coerceAtLeast(0))
    val question = if (effectiveFilter == ReviewFilter.WRITING_ONLY) null else filtered.getOrNull(safeIdx)
    val wrongCount = allQuestions.count { session.answers[it.questionId]?.selectedIndex != it.correctIndex }
    val flagCount = allQuestions.count { session.answers[it.questionId]?.isFlagged == true }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            ReviewTopBar(
                question = question,
                isWritingView = effectiveFilter == ReviewFilter.WRITING_ONLY,
                safeIdx = safeIdx,
                totalFiltered = filtered.size,
                isRegenerating = isRegenerating,
                onBack = onBack,
                onRegenerateSet = onRegenerateSet
            )
        },
        bottomBar = {
            if (effectiveFilter != ReviewFilter.WRITING_ONLY && filtered.isNotEmpty()) {
                ReviewBottomBar(safeIdx = safeIdx, lastIdx = filtered.lastIndex, onMoveReviewIndex = onMoveReviewIndex)
            }
        }
    ) { innerPadding ->
        ReviewDetailBody(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            session = session,
            effectiveFilter = effectiveFilter,
            allQuestionCount = allQuestions.size,
            wrongCount = wrongCount,
            flagCount = flagCount,
            question = question,
            audioState = audioState,
            isRegenerating = isRegenerating,
            errorMessage = errorMessage,
            onSelectFilter = onSelectFilter,
            onPlayAudio = onPlayAudio,
            onCycleSpeed = onCycleSpeed,
            onToggleLoop = onToggleLoop,
            onRegradeWriting = onRegradeWriting
        )
    }
}

@Composable
private fun ReviewDetailBody(
    modifier: Modifier,
    session: ExamSessionState,
    effectiveFilter: ReviewFilter,
    allQuestionCount: Int,
    wrongCount: Int,
    flagCount: Int,
    question: ExamQuestion?,
    audioState: AudioPlaybackUiState,
    isRegenerating: Boolean,
    errorMessage: String?,
    onSelectFilter: (ReviewFilter) -> Unit,
    onPlayAudio: (ExamQuestion) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleLoop: () -> Unit,
    onRegradeWriting: (String) -> Unit
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ReviewFilterChipsRow(
            filter = effectiveFilter,
            totalCount = allQuestionCount,
            wrongCount = wrongCount,
            flagCount = flagCount,
            writingCount = session.writingTasks.size,
            onSelectFilter = onSelectFilter
        )
        if (isRegenerating) {
            RegeneratingBannerCard()
        }
        if (!errorMessage.isNullOrBlank()) {
            ReviewErrorBanner(errorMessage = errorMessage)
        }
        if (effectiveFilter == ReviewFilter.WRITING_ONLY) {
            ReviewWritingSection(
                tasks = session.writingTasks,
                answers = session.writingAnswers,
                grades = session.writingGrades,
                isBusy = isRegenerating,
                onRegrade = onRegradeWriting
            )
        } else {
            ReviewQuestionBody(
                session = session,
                question = question,
                audioState = audioState,
                onPlayAudio = onPlayAudio,
                onCycleSpeed = onCycleSpeed,
                onToggleLoop = onToggleLoop
            )
        }
    }
}

private fun filterReviewQuestions(
    allQuestions: List<ExamQuestion>,
    session: ExamSessionState,
    filter: ReviewFilter
): List<ExamQuestion> = when (filter) {
    ReviewFilter.ALL -> allQuestions
    ReviewFilter.WRONG_ONLY -> allQuestions.filter {
        session.answers[it.questionId]?.selectedIndex != it.correctIndex
    }
    ReviewFilter.FLAGGED_ONLY -> allQuestions.filter { session.answers[it.questionId]?.isFlagged == true }
    ReviewFilter.LISTENING_ONLY -> allQuestions.filter { it.section == ExamSection.LISTENING }
    ReviewFilter.READING_ONLY -> allQuestions.filter { it.section == ExamSection.READING }
    ReviewFilter.WRITING_ONLY -> emptyList()
}

@Composable
private fun ReviewTopBar(
    question: ExamQuestion?,
    isWritingView: Boolean,
    safeIdx: Int,
    totalFiltered: Int,
    isRegenerating: Boolean,
    onBack: () -> Unit,
    onRegenerateSet: (ExamQuestion) -> Unit
) {
    TopikMockTopBar(
        title = when {
            isWritingView -> "復習・書き取り採点"
            question != null -> "復習・解説 (${safeIdx + 1} / $totalFiltered)"
            else -> "復習・解説"
        },
        subtitle = if (isWritingView) "쓰기（51〜54番）" else question?.part?.labelJa ?: "該当する問題はありません",
        onBack = onBack,
        actions = {
            if (!isWritingView && question != null) {
                TopBarIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.cd_regenerate),
                    onClick = { if (!isRegenerating) onRegenerateSet(question) },
                    tint = AppColors.Rose
                )
            }
        }
    )
}

@Composable
private fun ReviewBottomBar(safeIdx: Int, lastIdx: Int, onMoveReviewIndex: (Int) -> Unit) {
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
                    onClick = { onMoveReviewIndex(safeIdx - 1) },
                    enabled = safeIdx > 0,
                    modifier = Modifier
                        .height(48.dp)
                        .weight(0.42f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("前の問題", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onMoveReviewIndex(safeIdx + 1) },
                    enabled = safeIdx < lastIdx,
                    modifier = Modifier
                        .height(48.dp)
                        .weight(0.58f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) {
                    Text("次の問題", fontWeight = FontWeight.Bold)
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
private fun ReviewFilterChipsRow(
    filter: ReviewFilter,
    totalCount: Int,
    wrongCount: Int,
    flagCount: Int,
    writingCount: Int,
    onSelectFilter: (ReviewFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = filter == ReviewFilter.ALL,
            onClick = { onSelectFilter(ReviewFilter.ALL) },
            label = { Text("すべて ($totalCount)") }
        )
        FilterChip(
            selected = filter == ReviewFilter.WRONG_ONLY,
            onClick = { onSelectFilter(ReviewFilter.WRONG_ONLY) },
            label = { Text("誤答のみ ($wrongCount)") }
        )
        FilterChip(
            selected = filter == ReviewFilter.FLAGGED_ONLY,
            onClick = { onSelectFilter(ReviewFilter.FLAGGED_ONLY) },
            label = { Text("フラグ ($flagCount)") }
        )
        FilterChip(
            selected = filter == ReviewFilter.LISTENING_ONLY,
            onClick = { onSelectFilter(ReviewFilter.LISTENING_ONLY) },
            label = { Text("듣기") }
        )
        FilterChip(
            selected = filter == ReviewFilter.READING_ONLY,
            onClick = { onSelectFilter(ReviewFilter.READING_ONLY) },
            label = { Text("읽기") }
        )
        if (writingCount > 0) {
            FilterChip(
                selected = filter == ReviewFilter.WRITING_ONLY,
                onClick = { onSelectFilter(ReviewFilter.WRITING_ONLY) },
                label = { Text("쓰기 ($writingCount)") }
            )
        }
    }
}

@Composable
private fun RegeneratingBannerCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.PrimaryBg
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("この問題セットを再生成しています...", fontSize = 13.sp, color = AppColors.PrimaryDark)
        }
    }
}

@Composable
private fun ReviewErrorBanner(errorMessage: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.RoseBg
    ) {
        Text(errorMessage, color = AppColors.Rose, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
    }
}

@Composable
private fun ReviewQuestionBody(
    session: ExamSessionState,
    question: ExamQuestion?,
    audioState: AudioPlaybackUiState,
    onPlayAudio: (ExamQuestion) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleLoop: () -> Unit
) {
    if (question == null) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = AppColors.Surface,
            border = BorderStroke(1.dp, AppColors.Border)
        ) {
            Text(
                text = "この条件に該当する問題はありません。フィルターを切り替えてください。",
                fontSize = 13.sp,
                color = AppColors.TextMuted,
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }
    val hasAudio = question.section == ExamSection.LISTENING &&
        question.audioSpec?.let { spec ->
            spec.mainAudioPath != null || spec.optionAudioPaths.isNotEmpty() || spec.segmentAudioPaths.isNotEmpty()
        } == true
    if (hasAudio) {
        ReviewAudioBar(
            question = question,
            audioState = audioState,
            onPlayToggle = { onPlayAudio(question) },
            onCycleSpeed = onCycleSpeed,
            onToggleLoop = onToggleLoop
        )
    }
    question.graphicTable?.let { tbl -> GraphicTableCard(table = tbl) }
    ReviewQuestionAndOptionsCard(
        question = question,
        userSelectedIndex = session.answers[question.questionId]?.selectedIndex,
        activeOptionIndex = if (audioState.isPlaying) audioState.activeOptionIndex else null
    )
    ReviewScriptAndExplanationCard(question = question)
}
