package com.topikmock.topik.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.topikmock.topik.R
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.ui.components.StartLaunchTargetPickerHost
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopBarIconButton
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSession: (String) -> Unit
) {
    LaunchedEffect(Unit) {
        viewModel.refreshKeyStatus()
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreenContent(
        uiState = uiState,
        onOpenSettings = onOpenSettings,
        onOpenHistory = onOpenHistory,
        onStartMock = {
            if (!uiState.hasApiKey) {
                onOpenSettings()
            } else {
                viewModel.startNewMock(onOpenSession)
            }
        },
        onStartExistingMock = { viewModel.startExistingRandomMock(onOpenSession) },
        onResumeSession = { session -> onOpenSession(session.sessionId) },
        onStartPartPractice = { part ->
            if (!uiState.hasApiKey) {
                onOpenSettings()
            } else {
                viewModel.startPartPractice(part, onOpenSession)
            }
        },
        onStartExistingPartPractice = { part -> viewModel.startExistingRandomPartPractice(part, onOpenSession) }
    )
}

@Composable
internal fun HomeScreenContent(
    uiState: HomeUiState,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onStartMock: () -> Unit,
    onResumeSession: (com.topikmock.topik.domain.model.ExamSessionState) -> Unit,
    onStartPartPractice: (TopikPart) -> Unit,
    onStartExistingMock: () -> Unit = {},
    onStartExistingPartPractice: (TopikPart) -> Unit = {}
) {
    var launchTarget by remember { mutableStateOf<StartLaunchTarget?>(null) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            TopikMockTopBar(
                title = "TopikMock",
                subtitle = "${uiState.examType.label} 模擬試験",
                actions = {
                    TopBarIconButton(
                        ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_assessment),
                        stringResource(R.string.cd_history),
                        onOpenHistory
                    )
                    TopBarIconButton(Icons.Default.Settings, stringResource(R.string.cd_settings), onOpenSettings)
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            uiState.inProgressSession?.let { ResumeBannerCard(it) { onResumeSession(it) } }
            MockHeroCard(examType = uiState.examType) { launchTarget = StartLaunchTarget.Mock }
            LatestScoreCard(uiState.targetScore, uiState.latestCompletedSession)
            PartPracticeSection(examType = uiState.examType) { part ->
                launchTarget =
                    StartLaunchTarget.PartPractice(part)
            }
            ApiStatusBar(uiState.hasApiKey, uiState.activeModelName, onOpenSettings)
            OfficialDisclaimer()
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    StartLaunchTargetPickerHost(
        target = launchTarget,
        hasApiKey = uiState.hasApiKey,
        existingPool = uiState.existingPool,
        onStartNewMock = onStartMock,
        onStartExistingMock = onStartExistingMock,
        onStartNewPart = onStartPartPractice,
        onStartExistingPart = onStartExistingPartPractice,
        onDismiss = { launchTarget = null }
    )
}

@Composable
private fun ResumeBannerCard(session: com.topikmock.topik.domain.model.ExamSessionState, onResume: () -> Unit) {
    val detailText = when (session.stage) {
        ExamStage.LISTENING_U1 -> "듣기 前半 · 第${session.currentListeningIndexInUnit + 1}問"
        ExamStage.LISTENING_U2 -> "듣기 後半 · 第${session.currentListeningIndexInUnit + 1}問"
        ExamStage.READING_U1 ->
            "읽기 前半 · 第${session.currentReadingIndexInUnit + 1}問 (残り ${session.readingRemainingSeconds / 60}分)"
        ExamStage.READING_U2 ->
            "읽기 後半 · 第${session.currentReadingIndexInUnit + 1}問 (残り ${session.readingRemainingSeconds / 60}分)"
        ExamStage.WRITING, ExamStage.GENERATING_WRITING, ExamStage.GRADING_WRITING ->
            "쓰기 · 残り ${session.writingRemainingSeconds / 60}分"
        else -> if (session.allQuestions().isNotEmpty()) {
            "準備完了 · タップしてスタート"
        } else {
            "バックグラウンドで問題を作成中..."
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onResume),
        shape = RoundedCornerShape(14.dp),
        color = AppColors.AmberBg,
        border = BorderStroke(1.2.dp, AppColors.AmberBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("中断中の模試を再開できます", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
                Text(detailText, fontSize = 12.sp, color = AppColors.TextSecondary)
            }
            StatusPill(
                text = "再開",
                containerColor = AppColors.Amber,
                contentColor = AppColors.OnPrimary,
                icon = Icons.Default.PlayArrow
            )
        }
    }
}

@Composable
private fun MockHeroCard(examType: TopikExamType, onStartClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(AppColors.PrimaryDark, AppColors.PrimaryDeep)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HeroBadgeRow(examType)
            Text(
                text = "${examType.label} 模擬試験",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AppColors.OnPrimary
            )
            Text(
                text = if (examType == TopikExamType.TOPIK_I) {
                    "듣기 30問・읽기 40問（計70問／100分／200点満点）。本番と同じ順序・時間配分で通し演習できます。"
                } else {
                    "듣기 50問・쓰기 4問・읽기 50問（計104問／180分／300点満点）。쓰기 51〜54番は AI が採点します。"
                },
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = Color(0xFFE2E8F0)
            )
            HeroStartButton(onStartClick = onStartClick)
        }
    }
}

@Composable
private fun HeroBadgeRow(examType: TopikExamType) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusPill(
            text = if (examType == TopikExamType.TOPIK_I) "TOPIK I（70問）" else "TOPIK II（104問）",
            containerColor = Color(0xFF1E40AF),
            contentColor = Color(0xFFDBEAFE),
            borderColor = Color(0xFF60A5FA),
            icon = ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_auto_awesome)
        )
        StatusPill(
            text = if (examType == TopikExamType.TOPIK_I) "約100分 · 200点" else "約180分 · 300点",
            containerColor = Color(0xFF064E3B),
            contentColor = Color(0xFFA7F3D0),
            borderColor = Color(0xFF34D399),
            icon = ImageVector.vectorResource(com.topikmock.topik.R.drawable.ic_schedule)
        )
    }
}

@Composable
private fun HeroStartButton(onStartClick: () -> Unit) {
    Button(
        onClick = onStartClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = AppColors.Surface,
            contentColor = AppColors.PrimaryDark
        )
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(modifier = Modifier.size(6.dp))
        Text(
            text = "模擬テストを始める",
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun LatestScoreCard(targetScore: Int, latestSession: com.topikmock.topik.domain.model.ExamSessionState?) {
    val summary = latestSession?.summary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.2.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("最新の推定スコア", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.TextSecondary)
                StatusPill(
                    text = "目標 $targetScore",
                    containerColor = AppColors.PrimaryBg,
                    contentColor = AppColors.Primary,
                    useMonospace = true
                )
            }
            if (summary != null) {
                LatestScoreSummaryRow(summary = summary)
            } else {
                Text(
                    text = "まだ受験履歴がありません。最初の模試を始めてみましょう。",
                    fontSize = 12.sp,
                    color = AppColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun LatestScoreSummaryRow(summary: com.topikmock.topik.domain.model.EstimatedScoreSummary) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = "${summary.totalScore}",
                style = MaterialTheme.typography.headlineLarge,
                color = AppColors.PrimaryDark
            )
            Text(
                text = "/ ${summary.maxTotalScore} · ${summary.levelLabel}",
                fontSize = 12.sp,
                color = AppColors.TextMuted,
                style = TabularNumberStyle,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "듣기 ${summary.listeningScore}",
                fontSize = 13.sp,
                color = AppColors.Teal,
                style = TabularNumberStyle
            )
            Text(
                text = "읽기 ${summary.readingScore}",
                fontSize = 13.sp,
                color = AppColors.Primary,
                style = TabularNumberStyle
            )
            if (summary.examType.hasWriting) {
                Text(
                    text = "쓰기 ${summary.writingScore}",
                    fontSize = 13.sp,
                    color = AppColors.Violet,
                    style = TabularNumberStyle
                )
            }
        }
    }
}

@Composable
private fun PartPracticeSection(examType: TopikExamType, onStartPartPractice: (TopikPart) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("パート別ミニ演習", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            Text("短時間で弱点克服", fontSize = 12.sp, color = AppColors.TextMuted)
        }
        val tiles = practiceTiles(examType)
        tiles.chunked(2).forEach { rowTiles ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowTiles.forEach { tile ->
                    PartPracticeTile(tile.title, tile.detail, tile.color, {
                        onStartPartPractice(tile.part)
                    }, Modifier.weight(1f))
                }
                if (rowTiles.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private data class PracticeTile(val part: TopikPart, val title: String, val detail: String, val color: Color)

private fun practiceTiles(examType: TopikExamType): List<PracticeTile> {
    val blueprint = com.topikmock.topik.domain.engine.TopikBlueprint.forType(examType)
    val specs = listOf(
        blueprint.listeningUnit1,
        blueprint.listeningUnit2,
        blueprint.readingUnit1,
        blueprint.readingUnit2
    ).flatMap { it.parts }
    return TopikPart.objectiveParts(examType).mapNotNull { part ->
        val count = specs.filter { it.part == part }.sumOf { it.totalQuestions }
        if (count == 0) {
            null
        } else {
            val isListening = part.section == com.topikmock.topik.domain.model.ExamSection.LISTENING
            PracticeTile(
                part = part,
                title = part.labelJa,
                detail = "${count}問（" + if (isListening) "音声4択）" else "読解4択）",
                color = if (isListening) AppColors.Teal else AppColors.Primary
            )
        }
    }
}

@Composable
private fun PartPracticeTile(
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accentColor)
            Text(subtitle, fontSize = 12.sp, color = AppColors.TextMuted)
        }
    }
}

@Composable
private fun ApiStatusBar(hasApiKey: Boolean, modelName: String, onClick: () -> Unit) {
    val bg = if (hasApiKey) AppColors.TealBg else AppColors.RoseBg
    val border = if (hasApiKey) AppColors.TealBorder else AppColors.RoseBorder
    val iconColor = if (hasApiKey) AppColors.Teal else AppColors.Rose
    val label = if (hasApiKey) "AI設定済み ($modelName)" else "APIキー未設定（タップして入力）"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (hasApiKey) {
                        ImageVector.vectorResource(
                            com.topikmock.topik.R.drawable.ic_shield
                        )
                    } else {
                        Icons.Default.Warning
                    },
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = iconColor
            )
        }
    }
}

/** 非公式アプリであることの明記（TOPIK は韓国国立国際教育院の商標）。 */
@Composable
private fun OfficialDisclaimer() {
    Text(
        text = "本アプリは個人学習用の非公式アプリです。TOPIK は韓国国立国際教育院（NIIED）の" +
            "登録商標であり、本アプリは同機関および実施団体とは一切関係ありません。",
        fontSize = 11.sp,
        lineHeight = 16.sp,
        color = AppColors.TextMuted,
        modifier = Modifier.fillMaxWidth()
    )
}
