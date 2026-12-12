package com.topikmock.topik.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.R
import com.topikmock.topik.domain.gateway.AiModelConfig
import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.domain.model.TopikExamType
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ApiKeyCard(
    provider: AiProvider,
    apiKeyInput: String,
    showKey: Boolean,
    isTesting: Boolean,
    connectionMessage: String?,
    isSuccess: Boolean,
    onSelectProvider: (AiProvider) -> Unit,
    onToggleShowKey: () -> Unit,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit
) {
    val placeholderText = if (provider == AiProvider.OPEN_ROUTER) "sk-or-v1-... を入力" else "AIzaSy... を入力"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiProvider.entries.forEach { entry ->
                    FilterChip(
                        selected = provider == entry,
                        onClick = { onSelectProvider(entry) },
                        label = { Text(entry.displayName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AppColors.PrimaryBg,
                            selectedLabelColor = AppColors.PrimaryDark
                        )
                    )
                }
            }
            ApiKeyHeaderRow(provider = provider)
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = onApiKeyChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(placeholderText, fontSize = 13.sp) },
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = onToggleShowKey) {
                        val visRes = if (showKey) R.drawable.ic_visibility_off else R.drawable.ic_visibility
                        Icon(
                            imageVector = ImageVector.vectorResource(visRes),
                            contentDescription = null
                        )
                    }
                }
            )
            ConnectionTestButton(isTesting = isTesting, onTestConnection = onTestConnection)
            if (!connectionMessage.isNullOrBlank()) {
                StatusPill(
                    text = connectionMessage,
                    containerColor = if (isSuccess) AppColors.TealBg else AppColors.RoseBg,
                    contentColor = if (isSuccess) AppColors.Teal else AppColors.Rose,
                    borderColor = if (isSuccess) AppColors.TealBorder else AppColors.RoseBorder
                )
            }
        }
    }
}

@Composable
private fun ApiKeyHeaderRow(provider: AiProvider) {
    val label = if (provider == AiProvider.OPEN_ROUTER) {
        "OpenRouter API キー"
    } else {
        "Gemini API キー"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = AppColors.TextPrimary
        )
        StatusPill(
            text = "暗号化保護",
            containerColor = AppColors.PrimaryBg,
            contentColor = AppColors.Primary,
            icon = ImageVector.vectorResource(R.drawable.ic_key)
        )
    }
}

@Composable
private fun ConnectionTestButton(isTesting: Boolean, onTestConnection: () -> Unit) {
    OutlinedButton(
        onClick = onTestConnection,
        enabled = !isTesting,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AppColors.PrimaryBorder)
    ) {
        if (isTesting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = AppColors.Primary)
        }
        Spacer(modifier = Modifier.size(6.dp))
        Text("接続テスト", color = AppColors.Primary, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ModelSelectionCard(
    config: AiModelConfig,
    onSelectLlm: (String) -> Unit,
    onSelectTtsConversation: (String) -> Unit,
    onSelectTtsSingle: (String) -> Unit,
    onToggleSolver: (Boolean) -> Unit
) {
    val isOpenRouter = config.provider == AiProvider.OPEN_ROUTER
    val llmOptions = if (isOpenRouter) AiModelConfig.openRouterLlmCandidates else AiModelConfig.llmCandidates
    val ttsOptions = if (isOpenRouter) AiModelConfig.openRouterTtsCandidates else AiModelConfig.ttsCandidates
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (isOpenRouter) "OpenRouter 使用モデル" else "Google AI 使用モデル",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary
            )
            ModelChipGroup("問題・解説の作成", llmOptions, config.llmModel, onSelectLlm)
            ModelChipGroup("듣기音声（会話）", ttsOptions, config.ttsConversationModel, onSelectTtsConversation)
            ModelChipGroup("듣기音声（短文・選択肢）", ttsOptions, config.ttsSingleModel, onSelectTtsSingle)
            if (isOpenRouter) {
                Text(
                    "Kokoro は最安、Qwen は多言語に強く、fish-audio:free は無料（声は1種類）。" +
                        "会話と短文で別のモデルを選べます。",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = AppColors.TextMuted
                )
            }
            HorizontalDivider(color = AppColors.Border)
            SettingToggleRow(
                title = "問題の二重チェック（高精度検証）",
                subtitle = "生成後に別AIが問題を解き直し、正解が1つに決まるか検証します（生成時間・通信量が増えます）",
                checked = config.solverValidationEnabled,
                onCheckedChange = onToggleSolver
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelChipGroup(label: String, candidates: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            candidates.forEach { candidate ->
                FilterChip(
                    selected = selected == candidate,
                    onClick = { onSelect(candidate) },
                    label = { Text(candidate, fontSize = 12.sp, style = TabularNumberStyle) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AppColors.PrimaryBg,
                        selectedLabelColor = AppColors.PrimaryDark
                    )
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            Text(subtitle, fontSize = 12.sp, color = AppColors.TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = AppColors.Primary)
        )
    }
}

@Composable
internal fun ExamInfoCard(examType: TopikExamType) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("試験形式", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            Text(
                examType.descriptionJa,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = AppColors.TextMuted
            )
            StatusPill(
                text = if (examType == TopikExamType.TOPIK_I) "TOPIK I · 200点満点" else "TOPIK II · 300点満点",
                containerColor = AppColors.PrimaryBg,
                contentColor = AppColors.PrimaryDark
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TargetScoreCard(examType: TopikExamType, targetScore: Int, onSelectTargetScore: (Int) -> Unit) {
    val presets = if (examType == TopikExamType.TOPIK_I) {
        // 1급 80点 / 2급 140点の合格ラインと、2급 安定・満点。
        listOf(80, 140, 160, 200)
    } else {
        // 3級 120 / 4級 150 / 5級 190 / 6級 230 / 満点。
        listOf(120, 150, 190, 230, 300)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.Border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("目標スコア設定", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            Text(
                if (examType == TopikExamType.TOPIK_I) {
                    "듣기 100点 + 읽기 100点 = 200点満点。1級80点以上、2級140点以上。"
                } else {
                    "듣기 100点 + 쓰기 100点 + 읽기 100点 = 300点満点。3級120・4級150・5級190・6級230点以上。"
                },
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = AppColors.TextMuted
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { score ->
                    FilterChip(
                        selected = targetScore == score,
                        onClick = { onSelectTargetScore(score) },
                        label = { Text("$score", style = TabularNumberStyle, fontSize = 12.sp) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun CacheCard(usedMb: Int, limitMb: Int, onClearCache: () -> Unit) {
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
                Text(
                    "保存済みの音声・画像データ",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary
                )
                Text(
                    "$usedMb / $limitMb MB",
                    fontSize = 12.sp,
                    color = AppColors.TextSecondary,
                    style = TabularNumberStyle
                )
            }
            CacheUsageBar(usedMb = usedMb, limitMb = limitMb)
            CacheFooterRow(onClearCache = onClearCache)
        }
    }
}

@Composable
private fun CacheUsageBar(usedMb: Int, limitMb: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(AppColors.SurfaceAlt)
    ) {
        val fraction = (usedMb.toFloat() / limitMb.coerceAtLeast(1)).coerceIn(0.02f, 1f)
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(AppColors.Primary)
        )
    }
}

@Composable
private fun CacheFooterRow(onClearCache: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "上限を超えると古いデータから自動で整理されます",
            fontSize = 12.sp,
            color = AppColors.TextMuted,
            modifier = Modifier.weight(1f)
        )
        OutlinedButton(
            onClick = onClearCache,
            modifier = Modifier.height(48.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, AppColors.RoseBorder)
        ) {
            Icon(
                Icons.Default.Delete,
                contentDescription = null,
                tint = AppColors.Rose,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.size(4.dp))
            Text(
                "データ削除",
                color = AppColors.Rose,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
