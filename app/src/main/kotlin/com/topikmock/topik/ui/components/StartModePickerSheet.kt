package com.topikmock.topik.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.R
import com.topikmock.topik.domain.engine.ExistingPoolSummary
import com.topikmock.topik.domain.model.TopikPart
import com.topikmock.topik.ui.home.StartLaunchTarget
import com.topikmock.topik.ui.theme.AppColors

/** Convenience host wiring [StartLaunchTarget] to [StartModePickerSheet]. */
@Composable
fun StartLaunchTargetPickerHost(
    target: StartLaunchTarget?,
    hasApiKey: Boolean,
    existingPool: ExistingPoolSummary,
    onStartNewMock: () -> Unit,
    onStartExistingMock: () -> Unit,
    onStartNewPart: (TopikPart) -> Unit,
    onStartExistingPart: (TopikPart) -> Unit,
    onDismiss: () -> Unit
) {
    if (target == null) return
    val sheetTitle = when (target) {
        StartLaunchTarget.Mock -> "模擬試験"
        is StartLaunchTarget.PartPractice -> target.part.labelJa
    }
    val existingCount = when (target) {
        StartLaunchTarget.Mock -> existingPool.totalQuestions
        is StartLaunchTarget.PartPractice -> existingPool.countForPart(target.part)
    }
    StartModePickerSheet(
        title = sheetTitle,
        hasApiKey = hasApiKey,
        existingCount = existingCount,
        onSelectNew = {
            when (target) {
                StartLaunchTarget.Mock -> onStartNewMock()
                is StartLaunchTarget.PartPractice -> onStartNewPart(target.part)
            }
        },
        onSelectExistingRandom = {
            when (target) {
                StartLaunchTarget.Mock -> onStartExistingMock()
                is StartLaunchTarget.PartPractice -> onStartExistingPart(target.part)
            }
        },
        onDismiss = onDismiss
    )
}

/** Bottom sheet letting learners choose between generating new AI questions or sampling existing saved ones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartModePickerSheet(
    title: String,
    hasApiKey: Boolean,
    existingCount: Int,
    onSelectNew: () -> Unit,
    onSelectExistingRandom: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = AppColors.Background) {
        StartModePickerContent(
            title = title,
            hasApiKey = hasApiKey,
            existingCount = existingCount,
            onSelectNew = {
                onDismiss()
                onSelectNew()
            },
            onSelectExistingRandom = {
                onDismiss()
                onSelectExistingRandom()
            },
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun StartModePickerContent(
    title: String,
    hasApiKey: Boolean,
    existingCount: Int,
    onSelectNew: () -> Unit,
    onSelectExistingRandom: () -> Unit,
    onDismiss: () -> Unit
) {
    val canUseExisting = existingCount > 0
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
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = AppColors.TextPrimary)
                Text("出題方法を選んでください", fontSize = 12.sp, color = AppColors.TextMuted)
            }
            TopBarIconButton(Icons.Default.Close, stringResource(R.string.cd_close), onDismiss)
        }
        StartModeOptionCard(
            title = "新規で問題を作成",
            subtitle = if (hasApiKey) {
                "毎回新しい問題・音声を作成します（バックグラウンド継続対応）"
            } else {
                "利用するには設定画面でAPIキーを入力してください"
            },
            badgeText = if (hasApiKey) "AI作成" else "API設定へ",
            accentColor = AppColors.Primary,
            badgeBg = AppColors.PrimaryBg,
            borderColor = AppColors.PrimaryBorder,
            icon = ImageVector.vectorResource(R.drawable.ic_auto_awesome),
            enabled = true,
            onClick = onSelectNew
        )
        StartModeOptionCard(
            title = "既存問題からランダム出題",
            subtitle = if (canUseExisting) {
                "保存済みの${existingCount}問からランダムに出題します（無料・即スタート）"
            } else {
                "まだ保存済みの問題がありません（先に新規作成してください）"
            },
            badgeText = if (canUseExisting) "${existingCount}問 · 無料" else "0問",
            accentColor = AppColors.Teal,
            badgeBg = AppColors.TealBg,
            borderColor = if (canUseExisting) AppColors.TealBorder else AppColors.Border,
            icon = ImageVector.vectorResource(R.drawable.ic_repeat),
            enabled = canUseExisting,
            onClick = onSelectExistingRandom
        )
        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
private fun StartModeOptionCard(
    title: String,
    subtitle: String,
    badgeText: String,
    accentColor: Color,
    badgeBg: Color,
    borderColor: Color,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.2.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
                }
                StatusPill(text = badgeText, containerColor = badgeBg, contentColor = accentColor)
            }
            Text(subtitle, fontSize = 12.sp, color = AppColors.TextSecondary, lineHeight = 18.sp)
        }
    }
}
