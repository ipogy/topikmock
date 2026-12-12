package com.topikmock.topik.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.topikmock.topik.audio.AudioPlaybackUiState
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.ui.components.ChoiceOptionRow
import com.topikmock.topik.ui.components.ChoiceReviewState
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

@Composable
internal fun ReviewAudioBar(
    question: ExamQuestion,
    audioState: AudioPlaybackUiState,
    onPlayToggle: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleLoop: () -> Unit
) {
    val dur = audioState.durationMs.coerceAtLeast(1L)
    val pos = audioState.positionMs.coerceIn(0L, dur)
    val posStr = "%02d:%02d".format((pos / 1000) / 60, (pos / 1000) % 60)
    val durStr = "%02d:%02d".format((dur / 1000) / 60, (dur / 1000) % 60)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.PrimaryBg,
        border = BorderStroke(1.2.dp, AppColors.PrimaryBorder)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReviewAudioPlayButton(isPlaying = audioState.isPlaying, onClick = onPlayToggle)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { pos.toFloat() / dur.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = AppColors.Primary,
                    trackColor = AppColors.Surface
                )
                val statusLabel = audioState.currentLabel.ifBlank { question.audioSpec?.voicesLabel ?: "US" }
                Text(
                    text = "$posStr / $durStr · $statusLabel",
                    fontSize = 12.sp,
                    color = AppColors.PrimaryDark,
                    style = TabularNumberStyle
                )
            }
            StatusPill(
                text = "${audioState.speed}x",
                containerColor = AppColors.Surface,
                contentColor = AppColors.PrimaryDark,
                borderColor = AppColors.PrimaryBorder,
                useMonospace = true,
                modifier = Modifier.clickable(onClick = onCycleSpeed)
            )
            ReviewAudioLoopButton(loopEnabled = audioState.loopEnabled, onToggleLoop = onToggleLoop)
        }
    }
}

@Composable
private fun ReviewAudioPlayButton(isPlaying: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.size(48.dp),
        shape = RoundedCornerShape(999.dp),
        color = AppColors.Primary
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = if (isPlaying) {
                    ImageVector.vectorResource(
                        com.topikmock.topik.R.drawable.ic_pause
                    )
                } else {
                    Icons.Default.PlayArrow
                },
                contentDescription = stringResource(R.string.cd_play_pause),
                tint = AppColors.OnPrimary
            )
        }
    }
}

@Composable
private fun ReviewAudioLoopButton(loopEnabled: Boolean, onToggleLoop: () -> Unit) {
    Surface(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggleLoop),
        shape = RoundedCornerShape(10.dp),
        color = if (loopEnabled) AppColors.Primary else AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.PrimaryBorder)
    ) {
        IconButton(onClick = onToggleLoop) {
            Icon(
                imageVector = ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_repeat),
                contentDescription = null,
                tint = if (loopEnabled) AppColors.OnPrimary else AppColors.PrimaryDark
            )
        }
    }
}

@Composable
internal fun ReviewQuestionAndOptionsCard(
    question: ExamQuestion,
    userSelectedIndex: Int?,
    activeOptionIndex: Int? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val hidesScript = question.part == TopikPart.LISTENING_SHORT && question.listeningTurns.isNotEmpty()
            Text(
                text = if (hidesScript) {
                    "Q${question.globalNumber}."
                } else {
                    "Q${question.globalNumber}. ${question.prompt}"
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary
            )
            if (!hidesScript && question.promptJa.isNotBlank()) {
                Text(question.promptJa, fontSize = 12.sp, color = AppColors.TextMuted)
            }
            question.options.forEachIndexed { idx, opt ->
                val state = when {
                    idx == question.correctIndex -> ChoiceReviewState.CORRECT
                    idx == userSelectedIndex -> ChoiceReviewState.WRONG
                    else -> ChoiceReviewState.NONE
                }
                val activeMark = if (idx == activeOptionIndex) "▶ " else ""
                val suffix = when {
                    idx == question.correctIndex -> " (正解)"
                    idx == userSelectedIndex -> " (あなたの解答)"
                    else -> ""
                }
                ChoiceOptionRow(
                    label = opt.label,
                    text = "$activeMark${opt.text}$suffix",
                    isSelected = idx == activeOptionIndex,
                    isEliminated = false,
                    reviewState = state,
                    onSelect = {},
                    compact = true
                )
                if (opt.translationJa.isNotBlank()) {
                    Text(text = "  ${opt.translationJa}", fontSize = 12.sp, color = AppColors.TextMuted)
                }
            }
        }
    }
}

@Composable
internal fun ReviewScriptAndExplanationCard(question: ExamQuestion) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (question.listeningTurns.isNotEmpty()) {
                ReviewTranscriptSection(question = question)
            }
            if (question.passages.isNotEmpty()) {
                ReviewPassagesSection(question = question)
            }
            if (question.evidenceQuote.isNotBlank()) {
                EvidenceQuoteCard(quote = question.evidenceQuote)
            }
            Text("解説: ${question.explanationJa}", fontSize = 13.sp, color = AppColors.TextPrimary)
            if (question.distractorNotesJa.isNotBlank()) {
                Text("誤答理由: ${question.distractorNotesJa}", fontSize = 12.sp, color = AppColors.TextSecondary)
            }
            if (question.vocabulary.isNotEmpty()) {
                VocabularyChipsSection(question = question)
            }
        }
    }
}

@Composable
private fun ReviewTranscriptSection(question: ExamQuestion) {
    Text("音声スクリプト & 和訳", fontSize = 13.sp, fontWeight = FontWeight.Bold)
    question.listeningTurns.forEach { turn ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "${turn.roleName.ifBlank { turn.speakerId }}: ${turn.text}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            if (turn.translationJa.isNotBlank()) {
                Text(turn.translationJa, fontSize = 12.sp, color = AppColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun ReviewPassagesSection(question: ExamQuestion) {
    Text("パッセージ原文・和訳", fontSize = 13.sp, fontWeight = FontWeight.Bold)
    question.passages.forEach { doc ->
        Text(doc.docLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.PrimaryDark)
        Text(doc.bodyText, fontSize = 12.sp, color = AppColors.TextPrimary)
        if (doc.translationJa.isNotBlank()) {
            Text(doc.translationJa, fontSize = 12.sp, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun EvidenceQuoteCard(quote: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = AppColors.TealBg,
        border = BorderStroke(1.dp, AppColors.TealBorder)
    ) {
        Text(
            text = "根拠箇所: \"$quote\"",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextPrimary,
            modifier = Modifier.padding(8.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VocabularyChipsSection(question: ExamQuestion) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        question.vocabulary.forEach { vocab ->
            StatusPill(
                text = "${vocab.word}: ${vocab.meaningJa}",
                containerColor = AppColors.SurfaceAlt,
                contentColor = AppColors.TextPrimary
            )
        }
    }
}
