package com.topikmock.topik.ui.exam

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.R
import com.topikmock.topik.audio.AudioPlaybackUiState
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamUnit
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.ui.components.AudioWaveIndicator
import com.topikmock.topik.ui.components.ChoiceOptionRow
import com.topikmock.topik.ui.components.GraphicTableCard
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopBarIconButton
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors

@Composable
internal fun ListeningExamScreen(
    session: ExamSessionState,
    audioState: AudioPlaybackUiState,
    onSelectAnswer: (String, Int) -> Unit,
    onNextStep: () -> Unit,
    onPauseClick: () -> Unit
) {
    val unitQuestions = session.currentUnitQuestions()
    val currentIdx = session.currentListeningIndexInUnit.coerceIn(0, (unitQuestions.size - 1).coerceAtLeast(0))
    val currentQ = unitQuestions.getOrNull(currentIdx) ?: return
    val unitLabel = if (currentQ.unit == ExamUnit.UNIT_1) "Listening · 前半" else "Listening · 後半"
    val groupQuestions = if (currentQ.part.isListeningSet) {
        unitQuestions.drop(currentIdx).takeWhile { it.setGroupId == currentQ.setGroupId }
    } else {
        listOf(currentQ)
    }
    val countText = if (groupQuestions.size > 1) {
        "Q ${currentIdx + 1}-${currentIdx + groupQuestions.size} / ${unitQuestions.size}"
    } else {
        "Q ${currentIdx + 1} / ${unitQuestions.size}"
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            ListeningTopBar(unitLabel = unitLabel, countText = countText, onPauseClick = onPauseClick)
        },
        bottomBar = { ListeningNextBottomBar(onNextStep = onNextStep) }
    ) { innerPadding ->
        ListeningScrollContent(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            session = session,
            currentIdx = currentIdx,
            currentQ = currentQ,
            groupQuestions = groupQuestions,
            audioState = audioState,
            onSelectAnswer = onSelectAnswer
        )
    }
}

@Composable
private fun ListeningTopBar(unitLabel: String, countText: String, onPauseClick: () -> Unit) {
    TopikMockTopBar(
        title = unitLabel,
        subtitle = "音声は1回のみ流れます",
        actions = {
            StatusPill(
                text = countText,
                containerColor = AppColors.PrimaryBg,
                contentColor = AppColors.Primary,
                useMonospace = true
            )
            TopBarIconButton(
                icon = ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_pause),
                contentDescription = stringResource(R.string.cd_pause),
                onClick = onPauseClick
            )
        }
    )
}

@Composable
private fun ListeningNextBottomBar(onNextStep: () -> Unit) {
    Surface(color = AppColors.Surface) {
        Column {
            HorizontalDivider(color = AppColors.Border)
            OutlinedButton(
                onClick = onNextStep,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("次の問題へ進む", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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

@Composable
private fun ListeningScrollContent(
    modifier: Modifier,
    session: ExamSessionState,
    currentIdx: Int,
    currentQ: ExamQuestion,
    groupQuestions: List<ExamQuestion>,
    audioState: AudioPlaybackUiState,
    onSelectAnswer: (String, Int) -> Unit
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                text = currentQ.part.labelJa,
                containerColor = AppColors.TealBg,
                contentColor = AppColors.Teal,
                icon = ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_headphones)
            )
            StatusPill(
                text = currentQ.audioSpec?.voicesLabel ?: "F1",
                containerColor = AppColors.VioletBg,
                contentColor = AppColors.Violet
            )
        }
        AudioPlaybackBanner(audioState = audioState)
        currentQ.graphicTable?.let { table -> GraphicTableCard(table = table) }
        groupQuestions.forEachIndexed { offset, gq ->
            AudioQuestionSetCard(
                displayNo = currentIdx + offset + 1,
                question = gq,
                selectedIndex = session.answers[gq.questionId]?.selectedIndex,
                onSelect = { optIdx -> onSelectAnswer(gq.questionId, optIdx) }
            )
        }
    }
}

@Composable
private fun AudioPlaybackBanner(audioState: AudioPlaybackUiState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.PrimaryBg,
        border = BorderStroke(1.2.dp, AppColors.PrimaryBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_volume_up),
                        contentDescription = null,
                        tint = AppColors.Primary
                    )
                    Text(
                        text = audioState.currentLabel.ifBlank { "音声を準備しています..." },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.PrimaryDark
                    )
                }
                AudioWaveIndicator(isPlaying = audioState.isPlaying)
            }
        }
    }
}

@Composable
private fun AudioQuestionSetCard(displayNo: Int, question: ExamQuestion, selectedIndex: Int?, onSelect: (Int) -> Unit) {
    val heading = if (question.part == TopikPart.LISTENING_SHORT) {
        "$displayNo. 放送内容と一致する文を選びなさい"
    } else {
        "$displayNo. ${question.prompt}"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = heading,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary
            )
            question.options.forEachIndexed { idx, opt ->
                ChoiceOptionRow(
                    label = opt.label,
                    text = opt.text,
                    isSelected = selectedIndex == idx,
                    isEliminated = false,
                    onSelect = { onSelect(idx) },
                    compact = true
                )
            }
        }
    }
}
