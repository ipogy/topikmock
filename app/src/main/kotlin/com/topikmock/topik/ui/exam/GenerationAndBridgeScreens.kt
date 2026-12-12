package com.topikmock.topik.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.domain.engine.TopikScoreEngine
import com.topikmock.topik.domain.gateway.GenerationProgress
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.TopikLevel
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

@Composable
internal fun GenerationLoadingScreen(
    progress: GenerationProgress,
    isReadyToStart: Boolean = false,
    startLabel: String = "スタート",
    errorMessage: String?,
    onStart: () -> Unit = {},
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit = onCancel
) {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            TopikMockTopBar(
                title = if (isReadyToStart) "テストの準備完了" else "模擬テストの準備中",
                subtitle = if (isReadyToStart) "スタートを押すと始まります" else "バックグラウンドでも作成を継続します",
                onBack = onBack
            )
        },
        bottomBar = {
            GenerationBottomBar(
                isReadyToStart = isReadyToStart,
                startLabel = startLabel,
                onStart = onStart,
                onCancel = onCancel
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GenerationProgressCard(progress = progress, isReadyToStart = isReadyToStart)
            if (!errorMessage.isNullOrBlank()) {
                ErrorRetryCard(errorMessage = errorMessage, onRetry = onRetry)
            }
            IpRulesCard()
        }
    }
}

@Composable
private fun GenerationBottomBar(
    isReadyToStart: Boolean,
    startLabel: String,
    onStart: () -> Unit,
    onCancel: (() -> Unit)? = null
) {
    if (!isReadyToStart && onCancel == null) return
    Surface(color = AppColors.Surface) {
        Column {
            HorizontalDivider(color = AppColors.Border)
            if (isReadyToStart) {
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(startLabel, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            } else if (onCancel != null) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("生成をキャンセル", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GenerationProgressCard(progress: GenerationProgress, isReadyToStart: Boolean) {
    val accent = if (isReadyToStart) AppColors.Teal else AppColors.Primary
    val accentBg = if (isReadyToStart) AppColors.TealBg else AppColors.PrimaryBg
    val accentBorder = if (isReadyToStart) AppColors.TealBorder else AppColors.PrimaryBorder
    val pillIcon = if (isReadyToStart) {
        Icons.Default.CheckCircle
    } else {
        ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_auto_awesome)
    }
    val guideText = if (isReadyToStart) {
        "準備が整いました。下の「スタート」ボタンを押すと始まります。"
    } else {
        "他アプリへ切り替えても作成は継続します。完了後にスタートボタンが表示されます。"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.2.dp, accentBorder)
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(accentBg, AppColors.Surface)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(progress.stepTitle, accent, AppColors.OnPrimary, icon = pillIcon)
                Text("${progress.percent}%", fontSize = 18.sp, color = accent, style = TabularNumberStyle)
            }
            Text(progress.detail, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            LinearProgressIndicator(
                progress = { (progress.percent / 100f).coerceIn(0.02f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = accent,
                trackColor = AppColors.Surface
            )
            Text(text = guideText, fontSize = 12.sp, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun IpRulesCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.SurfaceAlt,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("オンライン IP テストの受験ルール", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                "• 듣기（前半→後半）のあと、TOPIK II では 쓰기、続いて 읽기（前半→後半）の順で進みます。",
                fontSize = 12.sp,
                color = AppColors.TextSecondary
            )
            Text("• 後半へ進んだあとは、前半の問題に戻ることはできません。", fontSize = 12.sp, color = AppColors.TextSecondary)
            Text("• 읽기 前半の残り時間は後半に繰り越されません。", fontSize = 12.sp, color = AppColors.TextSecondary)
        }
    }
}

@Composable
internal fun CatBridgeScreen(
    session: ExamSessionState,
    progress: GenerationProgress,
    isReadyToStart: Boolean = false,
    errorMessage: String?,
    onStart: () -> Unit = {},
    onRetry: () -> Unit
) {
    val isListeningBridge = session.stage == ExamStage.LISTENING_BRIDGE || session.stage == ExamStage.GENERATING_L_U2
    val unitTitle = if (isListeningBridge) "듣기 前半完了" else "읽기 前半完了"
    val targetLevel = session.targetLevel
    val unitQuestions = if (isListeningBridge) session.listeningUnit1 else session.readingUnit1
    val u1Count = TopikScoreEngine.countCorrect(unitQuestions, session.answers)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            TopikMockTopBar(
                title = unitTitle,
                subtitle = if (isReadyToStart) "後半の準備が完了しました" else "前半の結果分析と後半の準備"
            )
        },
        bottomBar = {
            GenerationBottomBar(
                isReadyToStart = isReadyToStart,
                startLabel = "後半をスタート",
                onStart = onStart
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CatBridgeSummaryCard(u1Count = u1Count, unitTotal = unitQuestions.size, targetLevel = targetLevel)
            BridgeUnitProgressCard(progress = progress)
            if (!errorMessage.isNullOrBlank()) {
                ErrorRetryCard(errorMessage = errorMessage, onRetry = onRetry)
            }
            BridgeUnitNoticeCard()
        }
    }
}

@Composable
private fun CatBridgeSummaryCard(u1Count: Int, unitTotal: Int, targetLevel: TopikLevel) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.2.dp, AppColors.TealBorder)
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(AppColors.TealBg, AppColors.Surface)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AppColors.Teal)
                Text("前半 ${unitTotal}問中 ${u1Count}問 正答", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
            CatTierLevelCard(targetLevel = targetLevel)
        }
    }
}

@Composable
private fun CatTierLevelCard(targetLevel: TopikLevel) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("出題レベル", fontSize = 12.sp, color = AppColors.TextMuted, fontWeight = FontWeight.SemiBold)
                StatusPill(
                    text = targetLevel.title,
                    containerColor = AppColors.VioletBg,
                    contentColor = AppColors.Violet,
                    borderColor = AppColors.VioletBorder
                )
            }
            val tierRange = if (targetLevel.level >= 3) 3..6 else 1..2
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                TopikLevel.entries.filter { it.level in tierRange }.forEach { tier ->
                    val barColor = when {
                        tier.level < targetLevel.level -> AppColors.Primary
                        tier.level == targetLevel.level -> AppColors.Violet
                        else -> AppColors.SurfaceAlt
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor)
                    )
                }
            }
            Text(
                text = "TOPIK は適応型ではないため、後半も ${targetLevel.title} 相当の難易度で固定です。",
                fontSize = 12.sp,
                color = AppColors.TextSecondary
            )
        }
    }
}

@Composable
private fun BridgeUnitProgressCard(progress: GenerationProgress) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.2.dp, AppColors.PrimaryBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(progress.stepTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.PrimaryDark)
                Text("${progress.percent}%", fontSize = 15.sp, color = AppColors.Primary, style = TabularNumberStyle)
            }
            LinearProgressIndicator(
                progress = { (progress.percent / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = AppColors.Primary,
                trackColor = AppColors.SurfaceAlt
            )
            Text(progress.detail, fontSize = 12.sp, color = AppColors.TextMuted)
        }
    }
}

@Composable
private fun BridgeUnitNoticeCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.AmberBg,
        border = BorderStroke(1.dp, AppColors.AmberBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = AppColors.Amber,
                    modifier = Modifier.size(16.dp)
                )
                Text("後半へ進む前のご注意", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "準備が完了すると「後半をスタート」ボタンが表示されます。前半の問題に戻ることはできません。",
                fontSize = 12.sp,
                color = AppColors.TextSecondary
            )
        }
    }
}

@Composable
private fun ErrorRetryCard(errorMessage: String, onRetry: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.RoseBg,
        border = BorderStroke(1.dp, AppColors.RoseBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(errorMessage, fontSize = 12.sp, color = AppColors.Rose, fontWeight = FontWeight.SemiBold)
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Rose)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.size(6.dp))
                Text("再試行する", fontWeight = FontWeight.Bold)
            }
        }
    }
}
