package com.topikmock.topik.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.topikmock.topik.R
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.ui.components.ScoreTrendCanvas
import com.topikmock.topik.ui.components.StartModePickerSheet
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopBarIconButton
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSessionReview: (String) -> Unit,
    onStartDrillSession: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryScreenContent(
        uiState = uiState,
        onBack = onBack,
        onOpenSettings = onOpenSettings,
        onOpenReview = onOpenSessionReview,
        onStartWeakPartDrill = { part ->
            if (!uiState.hasApiKey) {
                onOpenSettings()
            } else {
                viewModel.startWeakPartDrill(part, onStartDrillSession)
            }
        },
        onStartExistingWeakPartDrill = { part -> viewModel.startExistingWeakPartDrill(part, onStartDrillSession) }
    )
}

@Composable
internal fun HistoryScreenContent(
    uiState: HistoryUiState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReview: (String) -> Unit,
    onStartWeakPartDrill: (TopikPart) -> Unit,
    onStartExistingWeakPartDrill: (TopikPart) -> Unit = {}
) {
    var pendingDrillPart by remember { mutableStateOf<TopikPart?>(null) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            TopikMockTopBar(
                title = "学習履歴・スコア分析",
                subtitle = "直近の成長と弱点パート",
                onBack = onBack,
                actions = {
                    TopBarIconButton(Icons.Default.Settings, stringResource(R.string.cd_settings), onOpenSettings)
                }
            )
        }
    ) { innerPadding ->
        HistoryListBody(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            uiState = uiState,
            onOpenReview = onOpenReview,
            onRequestDrill = { pendingDrillPart = it }
        )
    }

    pendingDrillPart?.let { part ->
        StartModePickerSheet(
            title = part.labelJa,
            hasApiKey = uiState.hasApiKey,
            existingCount = uiState.existingPool.countForPart(part),
            onSelectNew = { onStartWeakPartDrill(part) },
            onSelectExistingRandom = { onStartExistingWeakPartDrill(part) },
            onDismiss = { pendingDrillPart = null }
        )
    }
}

@Composable
private fun HistoryListBody(
    modifier: Modifier,
    uiState: HistoryUiState,
    onOpenReview: (String) -> Unit,
    onRequestDrill: (TopikPart) -> Unit
) {
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            ScoreTrendCard(
                points = uiState.trendPoints,
                targetScore = uiState.targetScore,
                maxScore = uiState.maxScore
            )
        }
        if (uiState.weakestPart != null) {
            item {
                WeakestPartCard(uiState.weakestPart, uiState.weakestPartAccuracy) {
                    onRequestDrill(uiState.weakestPart)
                }
            }
        }
        item { Text("過去の模試・演習履歴", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary) }
        if (uiState.completedSessions.isEmpty()) {
            item { EmptyHistoryCard() }
        } else {
            items(uiState.completedSessions, key = { it.sessionId }) { session ->
                HistorySessionRow(session = session, onClick = { onOpenReview(session.sessionId) })
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ScoreTrendCard(points: List<Pair<String, Int>>, targetScore: Int, maxScore: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("推定スコア推移（直近6回）", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                StatusPill(
                    text = "目標 $targetScore / $maxScore",
                    containerColor = AppColors.TealBg,
                    contentColor = AppColors.Teal,
                    useMonospace = true
                )
            }
            ScoreTrendCanvas(points = points, targetScore = targetScore)
        }
    }
}

@Composable
private fun WeakestPartCard(weakestPart: TopikPart, accuracy: Int, onStartWeakPartDrill: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.AmberBg,
        border = BorderStroke(1.2.dp, AppColors.AmberBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "最優先の弱点: ${weakestPart.labelJa}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary
                )
                Text(
                    text = "正答率 $accuracy%",
                    fontSize = 12.sp,
                    color = AppColors.Amber,
                    style = TabularNumberStyle
                )
            }
            Button(
                onClick = onStartWeakPartDrill,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Amber)
            ) {
                Icon(
                    ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_headphones),
                    contentDescription = null
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    "${weakestPart.labelJa} 集中演習を開始",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun EmptyHistoryCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Text(
            text = "完了済みの模試はまだありません。",
            fontSize = 13.sp,
            color = AppColors.TextMuted,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun HistorySessionRow(session: ExamSessionState, onClick: () -> Unit) {
    val summary = session.summary ?: return
    val dateStr = SimpleDateFormat("MM/dd HH:mm", Locale.JAPAN).format(Date(session.updatedAtEpochMs))
    val writingPart = if (summary.examType.hasWriting) " / 쓰기 ${summary.writingScore}" else ""
    val detailText = "듣기 ${summary.listeningScore} / 읽기 ${summary.readingScore}$writingPart · " +
        "${summary.totalCorrect}/${summary.totalQuestions}問"
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "$dateStr · ${session.title}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary
                )
                Text(
                    detailText,
                    fontSize = 12.sp,
                    color = AppColors.TextMuted
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${summary.totalScore} 点",
                    fontSize = 15.sp,
                    color = AppColors.PrimaryDark,
                    style = TabularNumberStyle
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = AppColors.TextMuted
                )
            }
        }
    }
}
