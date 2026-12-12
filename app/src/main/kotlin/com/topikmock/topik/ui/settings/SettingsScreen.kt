package com.topikmock.topik.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.sendTestNotification()
    }
    SettingsScreenContent(
        uiState = uiState,
        onBack = onBack,
        onSelectProvider = viewModel::selectProvider,
        onApiKeyChange = viewModel::updateApiKeyInput,
        onTestConnection = viewModel::testConnection,
        onSelectLlm = { model -> viewModel.updateModelConfig { it.copy(llmModel = model) } },
        onSelectTtsConversation = { model -> viewModel.updateModelConfig { it.copy(ttsConversationModel = model) } },
        onSelectTtsSingle = { model -> viewModel.updateModelConfig { it.copy(ttsSingleModel = model) } },
        onToggleSolver = { enabled -> viewModel.updateModelConfig { it.copy(solverValidationEnabled = enabled) } },
        onSelectTargetScore = viewModel::updateTargetScore,
        onClearCache = viewModel::clearCache,
        onSave = { viewModel.saveAll(onBack) },
        onSendTestNotification = {
            val needsGrant = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            if (needsGrant) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.sendTestNotification()
            }
        }
    )
}

@Composable
internal fun SettingsScreenContent(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onSelectLlm: (String) -> Unit,
    onSelectTtsConversation: (String) -> Unit,
    onSelectTtsSingle: (String) -> Unit,
    onToggleSolver: (Boolean) -> Unit,
    onSelectTargetScore: (Int) -> Unit,
    onClearCache: () -> Unit,
    onSave: () -> Unit,
    onSendTestNotification: () -> Unit = {},
    onSelectProvider: (AiProvider) -> Unit = {}
) {
    var showKey by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppColors.Background,
        topBar = {
            TopikMockTopBar(
                title = "AI・出題設定",
                subtitle = "AIサービス・音声・難易度オプション",
                onBack = onBack
            )
        },
        bottomBar = { SettingsSaveBottomBar(onSave = onSave) }
    ) { innerPadding ->
        SettingsBodyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            uiState = uiState,
            showKey = showKey,
            onSelectProvider = onSelectProvider,
            onToggleShowKey = { showKey = !showKey },
            onApiKeyChange = onApiKeyChange,
            onTestConnection = onTestConnection,
            onSelectLlm = onSelectLlm,
            onSelectTtsConversation = onSelectTtsConversation,
            onSelectTtsSingle = onSelectTtsSingle,
            onToggleSolver = onToggleSolver,
            onSelectTargetScore = onSelectTargetScore,
            onClearCache = onClearCache,
            onSendTestNotification = onSendTestNotification
        )
    }
}

@Composable
private fun SettingsSaveBottomBar(onSave: () -> Unit) {
    Surface(color = AppColors.Surface) {
        Column {
            HorizontalDivider(color = AppColors.Border)
            Button(
                onClick = onSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.size(6.dp))
                Text("設定を保存", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingsBodyColumn(
    modifier: Modifier,
    uiState: SettingsUiState,
    showKey: Boolean,
    onSelectProvider: (AiProvider) -> Unit,
    onToggleShowKey: () -> Unit,
    onApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onSelectLlm: (String) -> Unit,
    onSelectTtsConversation: (String) -> Unit,
    onSelectTtsSingle: (String) -> Unit,
    onToggleSolver: (Boolean) -> Unit,
    onSelectTargetScore: (Int) -> Unit,
    onClearCache: () -> Unit,
    onSendTestNotification: () -> Unit
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ApiKeyCard(
            provider = uiState.settings.modelConfig.provider,
            apiKeyInput = uiState.apiKeyInput,
            showKey = showKey,
            isTesting = uiState.isTestingConnection,
            connectionMessage = uiState.connectionMessage,
            isSuccess = uiState.isConnectionSuccess,
            onSelectProvider = onSelectProvider,
            onToggleShowKey = onToggleShowKey,
            onApiKeyChange = onApiKeyChange,
            onTestConnection = onTestConnection
        )
        ExamInfoCard(examType = uiState.examType)
        ModelSelectionCard(
            config = uiState.settings.modelConfig,
            onSelectLlm = onSelectLlm,
            onSelectTtsConversation = onSelectTtsConversation,
            onSelectTtsSingle = onSelectTtsSingle,
            onToggleSolver = onToggleSolver
        )
        TargetScoreCard(
            examType = uiState.examType,
            targetScore = uiState.settings.targetScore,
            onSelectTargetScore = onSelectTargetScore
        )
        CacheCard(
            usedMb = uiState.usedCacheMb,
            limitMb = uiState.settings.audioCacheLimitMb,
            onClearCache = onClearCache
        )
        NotificationPreviewCard(
            notificationMessage = uiState.notificationMessage,
            onSendTestNotification = onSendTestNotification
        )
        Text(
            text = "本アプリは非公式の学習用アプリです。TOPIK は韓国国立国際教育院（NIIED）の登録商標であり、" +
                "本アプリは同機関・実施団体とは関係ありません。生成される問題・音声は AI によるもので、" +
                "公式の過去問ではありません。",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = AppColors.TextMuted,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun NotificationPreviewCard(notificationMessage: String?, onSendTestNotification: () -> Unit) {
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
                Text("お知らせ通知", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            }
            Text(
                text = "問題の作成完了や模試の終了時に、通知でお知らせします。",
                fontSize = 12.sp,
                color = AppColors.TextMuted
            )
            if (!notificationMessage.isNullOrBlank()) {
                StatusPill(
                    text = notificationMessage,
                    containerColor = AppColors.TealBg,
                    contentColor = AppColors.Teal,
                    borderColor = AppColors.TealBorder
                )
            }
            OutlinedButton(
                onClick = onSendTestNotification,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, AppColors.PrimaryBorder)
            ) {
                Icon(Icons.Default.Notifications, contentDescription = null, tint = AppColors.Primary)
                Spacer(modifier = Modifier.size(6.dp))
                Text("テスト通知を送る", color = AppColors.Primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}
