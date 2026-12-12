package com.topikmock.topik.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.R
import com.topikmock.topik.domain.model.EstimatedScoreSummary
import com.topikmock.topik.domain.model.ExamSection
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.ui.components.AccuracyProgressRow
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopBarIconButton
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

private object ResultThresholds {
    const val AMBER_PERCENT = 75
}

@Composable
internal fun ExamResultScreen(session: ExamSessionState, onOpenReview: () -> Unit, onGoHome: () -> Unit) {
    val summary = session.summary ?: return
    val wrongCount = (summary.totalQuestions - summary.totalCorrect).coerceAtLeast(0)
    val accPct = if (summary.totalQuestions == 0) {
        0.0
    } else {
        (summary.totalCorrect * 100.0) / summary.totalQuestions
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            TopikMockTopBar(
                title = "模試結果サマリー",
                subtitle = "${session.title} · ${summary.totalQuestions}問 完了",
                actions = {
                    TopBarIconButton(
                        icon = Icons.Default.Home,
                        contentDescription = stringResource(R.string.cd_home),
                        onClick = onGoHome
                    )
                }
            )
        },
        bottomBar = { ResultReviewBottomBar(wrongCount = wrongCount, onOpenReview = onOpenReview) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OverallScoreHeroCard(summary = summary, accPct = accPct)
            SectionScoreBreakdownRow(summary = summary)
            if (summary.examType.hasWriting) WritingScoreCard(summary = summary)
            PartAccuracyBreakdownCard(summary = summary)
        }
    }
}

@Composable
private fun ResultReviewBottomBar(wrongCount: Int, onOpenReview: () -> Unit) {
    Surface(color = AppColors.Surface) {
        Column {
            HorizontalDivider(color = AppColors.Border)
            Button(
                onClick = onOpenReview,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
            ) {
                Icon(ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_menu_book), contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("解説・復習モードへ進む（誤答 ${wrongCount}問）", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun OverallScoreHeroCard(summary: EstimatedScoreSummary, accPct: Double) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(AppColors.PrimaryDark, AppColors.PrimaryDeep)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "推定総合スコア / ${summary.maxTotalScore}",
                    fontSize = 13.sp,
                    color = Color(0xFFCBD5E1),
                    fontWeight = FontWeight.SemiBold
                )
                StatusPill(
                    text = summary.levelLabel,
                    containerColor = if (summary.level > 0) Color(0xFF065F46) else Color(0xFF7C2D12),
                    contentColor = Color(0xFFECFDF5)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "${summary.totalScore}",
                    fontSize = 36.sp,
                    color = AppColors.OnPrimary,
                    style = TabularNumberStyle
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "級判定 ${summary.levelLabel}",
                        fontSize = 12.sp,
                        color = Color(0xFF93C5FD),
                        style = TabularNumberStyle
                    )
                    Text(
                        text = "正答 ${summary.totalCorrect} / ${summary.totalQuestions}問 (${"%.1f".format(accPct)}%)",
                        fontSize = 12.sp,
                        color = Color(0xFFE2E8F0),
                        style = TabularNumberStyle
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionScoreBreakdownRow(summary: EstimatedScoreSummary) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionScoreCard(
            title = "듣기",
            score = summary.listeningScore,
            u1Correct = summary.lUnit1Correct,
            u1Total = summary.lUnit1Total,
            u2Correct = summary.lUnit2Correct,
            u2Total = summary.lUnit2Total,
            accentColor = AppColors.Teal,
            modifier = Modifier.weight(1f)
        )
        SectionScoreCard(
            title = "읽기",
            score = summary.readingScore,
            u1Correct = summary.rUnit1Correct,
            u1Total = summary.rUnit1Total,
            u2Correct = summary.rUnit2Correct,
            u2Total = summary.rUnit2Total,
            accentColor = AppColors.Primary,
            modifier = Modifier.weight(1f)
        )
        if (summary.examType.hasWriting) {
            WritingSummaryScoreCard(summary = summary, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun WritingSummaryScoreCard(summary: EstimatedScoreSummary, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("쓰기", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.Violet)
            Text(
                "${summary.writingScore} / 100",
                fontSize = 18.sp,
                color = AppColors.TextPrimary,
                style = TabularNumberStyle
            )
            Text(
                text = if (summary.writingGraded) "AI採点" else "未採点",
                fontSize = 12.sp,
                color = AppColors.TextSecondary,
                style = TabularNumberStyle
            )
            Text(
                text = if (!summary.writingGraded) {
                    "採点待ち"
                } else {
                    summary.writingTaskLabels.zip(summary.writingTaskScores)
                        .joinToString(" · ") { (label, s) -> "$label $s" }
                },
                fontSize = 11.sp,
                color = AppColors.TextMuted,
                style = TabularNumberStyle
            )
        }
    }
}

@Composable
private fun WritingScoreCard(summary: EstimatedScoreSummary) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.VioletBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("쓰기（작문）の AI 採点", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            if (!summary.writingGraded) {
                Text(
                    "書き取りの採点結果がありません。復習画面から再採点できます。",
                    fontSize = 12.sp,
                    color = AppColors.TextMuted
                )
            } else {
                summary.writingTaskLabels.zip(summary.writingTaskScores)
                    .zip(summary.writingTaskMaxScores)
                    .forEach { (labelAndScore, maxScore) ->
                        val (label, score) = labelAndScore
                        Text(
                            "$label: $score / $maxScore",
                            fontSize = 12.sp,
                            color = AppColors.Violet,
                            style = TabularNumberStyle
                        )
                    }
                summary.writingFeedbackJa.forEach { feedback ->
                    Text(feedback, fontSize = 12.sp, lineHeight = 18.sp, color = AppColors.TextSecondary)
                }
            }
            Text(
                "TOPIK II の級判定は総合得点（300点満点）で行われます。3級120点・4級150点・5級190点・6級230点が目安です。",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = AppColors.TextMuted
            )
        }
    }
}

@Composable
private fun PartAccuracyBreakdownCard(summary: EstimatedScoreSummary) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "パート別正答率（計 ${summary.totalCorrect} / ${summary.totalQuestions}問）",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            summary.partStats.forEach { stat ->
                val isListening = stat.part.section == ExamSection.LISTENING
                val barColor = when {
                    isListening && stat.accuracyPercent < ResultThresholds.AMBER_PERCENT -> AppColors.Amber
                    isListening -> AppColors.Teal
                    else -> AppColors.Primary
                }
                AccuracyProgressRow(
                    partLabel = stat.part.labelJa,
                    detailText = "${stat.correctCount} / ${stat.totalCount}",
                    percent = stat.accuracyPercent,
                    barColor = barColor
                )
            }
        }
    }
}

@Composable
private fun SectionScoreCard(
    title: String,
    score: Int,
    u1Correct: Int,
    u1Total: Int,
    u2Correct: Int,
    u2Total: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val totalCorrect = u1Correct + u2Correct
    val totalQuestions = u1Total + u2Total
    val pct = if (totalQuestions == 0) 0.0 else (totalCorrect * 100.0) / totalQuestions
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accentColor)
            Text("$score / 100", fontSize = 18.sp, color = AppColors.TextPrimary, style = TabularNumberStyle)
            Text(
                text = "$totalCorrect/${totalQuestions}問 · ${"%.1f".format(pct)}%",
                fontSize = 12.sp,
                color = AppColors.TextSecondary,
                style = TabularNumberStyle
            )
            Text(
                text = if (u2Total > 0) "前半 ${u1Correct}問 · 後半 ${u2Correct}問" else "パート演習",
                fontSize = 12.sp,
                color = AppColors.TextMuted,
                style = TabularNumberStyle
            )
        }
    }
}
