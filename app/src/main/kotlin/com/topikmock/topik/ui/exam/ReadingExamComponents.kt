package com.topikmock.topik.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.topikmock.topik.domain.model.DocumentPassage
import com.topikmock.topik.domain.model.ExamMode
import com.topikmock.topik.domain.model.ExamQuestion
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.domain.model.UserAnswerRecord
import com.topikmock.topik.ui.components.ChoiceOptionRow
import com.topikmock.topik.ui.components.GraphicTableCard
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopBarIconButton
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

@Composable
internal fun PassageViewerCard(question: ExamQuestion) {
    var selectedDocIdx by remember(question.setGroupId) { mutableIntStateOf(0) }
    val safeIdx = selectedDocIdx.coerceIn(0, question.passages.lastIndex)
    val doc = question.passages[safeIdx]

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (question.passages.size > 1) {
                PassageTabRow(
                    passages = question.passages,
                    selectedIdx = safeIdx,
                    onSelectIdx = { selectedDocIdx = it }
                )
            }
            if (doc.metadataLines.isNotEmpty() || doc.titleOrSubject.isNotBlank()) {
                PassageMetadataBox(doc = doc)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(text = doc.bodyText, fontSize = 13.sp, lineHeight = 20.sp, color = AppColors.TextPrimary)
                doc.tableData?.let { tbl -> GraphicTableCard(table = tbl) }
            }
        }
    }
}

@Composable
private fun PassageTabRow(passages: List<DocumentPassage>, selectedIdx: Int, onSelectIdx: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        passages.forEachIndexed { idx, p ->
            val active = idx == selectedIdx
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onSelectIdx(idx) },
                shape = RoundedCornerShape(999.dp),
                color = if (active) AppColors.Primary else AppColors.SurfaceAlt
            ) {
                Text(
                    text = p.docLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) AppColors.OnPrimary else AppColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun PassageMetadataBox(doc: DocumentPassage) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(AppColors.SurfaceAlt)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (doc.titleOrSubject.isNotBlank()) {
            Text(doc.titleOrSubject, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.PrimaryDark)
        }
        doc.metadataLines.forEach { line ->
            Text(line, fontSize = 12.sp, color = AppColors.TextSecondary)
        }
    }
}

@Composable
internal fun ReadingQuestionCard(
    question: ExamQuestion,
    displayNo: Int,
    answerRecord: UserAnswerRecord,
    onSelect: (Int) -> Unit,
    onToggleEliminate: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val headerTag = if (question.part == TopikPart.READING_FILL && question.blankMarkerNumber != null) {
                "Question $displayNo · Blank [${question.blankMarkerNumber}]"
            } else {
                "Question $displayNo"
            }
            StatusPill(text = headerTag, containerColor = AppColors.PrimaryBg, contentColor = AppColors.Primary)
            Text(
                text = question.prompt,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary
            )
            Text("選択肢をタップで回答 · 右の × で候補を除外", fontSize = 12.sp, color = AppColors.TextMuted)
            question.options.forEachIndexed { idx, opt ->
                ChoiceOptionRow(
                    label = opt.label,
                    text = opt.text,
                    isSelected = answerRecord.selectedIndex == idx,
                    isEliminated = idx in answerRecord.eliminatedIndices,
                    onSelect = { onSelect(idx) },
                    onToggleEliminate = { onToggleEliminate(idx) },
                    compact = question.part == TopikPart.READING_LONG
                )
            }
        }
    }
}

@Composable
internal fun QuestionGridSheetContent(
    session: ExamSessionState,
    timerText: String,
    unitQuestions: List<ExamQuestion>,
    currentIdx: Int,
    onJump: (Int) -> Unit,
    onClose: () -> Unit,
    onSubmit: () -> Unit
) {
    val answeredCount = unitQuestions.count { session.answers[it.questionId]?.selectedIndex != null }
    val unansweredCount = unitQuestions.size - answeredCount
    val flaggedCount = unitQuestions.count { session.answers[it.questionId]?.isFlagged == true }
    val isSubmitFinal = session.mode == ExamMode.PART_PRACTICE || session.stage == ExamStage.READING_U2
    val submitLabel = if (isSubmitFinal) "テストを完了して採点する" else "前半を提出して後半へ進む"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("問題一覧・提出確認", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            TopBarIconButton(Icons.Default.Close, stringResource(R.string.cd_close), onClose)
        }
        QuestionGridStatsRow(timerText, answeredCount, unitQuestions.size, flaggedCount)
        QuestionGridMatrix(session, unitQuestions, currentIdx, onJump)
        if (unansweredCount > 0) {
            UnansweredWarningBanner(unansweredCount, isSubmitFinal)
        }
        Button(
            onClick = onSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
        ) {
            Text(submitLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun QuestionGridStatsRow(timerText: String, answeredCount: Int, totalCount: Int, flaggedCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusPill(
            text = "残り $timerText",
            containerColor = AppColors.RoseBg,
            contentColor = AppColors.Rose,
            borderColor = AppColors.RoseBorder,
            useMonospace = true
        )
        Text(
            text = "解答済 $answeredCount / $totalCount",
            fontSize = 13.sp,
            style = TabularNumberStyle,
            color = AppColors.PrimaryDark
        )
        StatusPill(
            text = "フラグ $flaggedCount",
            containerColor = AppColors.AmberBg,
            contentColor = AppColors.Amber,
            borderColor = AppColors.AmberBorder,
            icon = ImageVector.vectorResource(R.drawable.ic_flag)
        )
    }
}

@Composable
private fun QuestionGridMatrix(
    session: ExamSessionState,
    unitQuestions: List<ExamQuestion>,
    currentIdx: Int,
    onJump: (Int) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 280.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(unitQuestions) { idx, q ->
            val ans = session.answers[q.questionId]
            val isCurrent = idx == currentIdx
            val isFlagged = ans?.isFlagged == true
            val isAnswered = ans?.selectedIndex != null
            val (bg, brd, fg) = when {
                isCurrent -> Triple(AppColors.Primary, AppColors.PrimaryDark, AppColors.OnPrimary)
                isFlagged -> Triple(AppColors.AmberBg, AppColors.Amber, AppColors.Amber)
                isAnswered -> Triple(AppColors.PrimaryBg, AppColors.PrimaryBorder, AppColors.PrimaryDark)
                else -> Triple(AppColors.Surface, AppColors.BorderBright, AppColors.TextMuted)
            }
            Surface(
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onJump(idx) },
                shape = RoundedCornerShape(10.dp),
                color = bg,
                border = BorderStroke(if (isCurrent) 2.dp else 1.2.dp, brd)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("${idx + 1}", fontSize = 14.sp, color = fg, style = TabularNumberStyle)
                }
            }
        }
    }
}

@Composable
private fun UnansweredWarningBanner(unansweredCount: Int, isSubmitFinal: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.AmberBg,
        border = BorderStroke(1.dp, AppColors.AmberBorder)
    ) {
        val suffix = if (isSubmitFinal) "" else "提出後は前半の問題に戻れません。"
        Text(
            text = "未解答が $unansweredCount 問あります。$suffix",
            fontSize = 12.sp,
            color = AppColors.TextPrimary,
            modifier = Modifier.padding(12.dp)
        )
    }
}
