package com.topikmock.topik.ui.exam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.domain.model.ExamSessionState
import com.topikmock.topik.domain.model.ExamStage
import com.topikmock.topik.domain.model.WritingTask
import com.topikmock.topik.domain.model.WritingTaskType
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.components.TopikMockTopBar
import com.topikmock.topik.ui.theme.AppColors
import com.topikmock.topik.ui.theme.TabularNumberStyle

/**
 * TOPIK II 쓰기 51〜54番の解答画面。
 *
 * Shows one task at a time with a countdown timer, live character count against the minimum,
 * and a submit action that triggers AI grading.
 */
@Composable
fun WritingExamScreen(
    session: ExamSessionState,
    errorMessage: String? = null,
    onAnswerChange: (String, String) -> Unit,
    onSubmit: () -> Unit,
    onRetry: () -> Unit = {},
    onPauseClick: () -> Unit
) {
    val tasks = session.writingTasks
    var selectedIndex by remember { mutableIntStateOf(0) }
    var confirmSubmit by remember { mutableStateOf(false) }

    if (session.stage == ExamStage.GENERATING_WRITING || session.stage == ExamStage.GRADING_WRITING) {
        WritingBusyOverlay(isGrading = session.stage == ExamStage.GRADING_WRITING)
        return
    }

    val task = tasks.getOrNull(selectedIndex)
    if (task == null) {
        WritingErrorEmptyState(
            errorMessage = errorMessage ?: "書き取り問題を作成できませんでした。",
            onRetry = onRetry,
            onBack = onPauseClick
        )
        return
    }
    WritingTaskWorkspace(
        session = session,
        tasks = tasks,
        selectedIndex = selectedIndex,
        task = task,
        onSelectTask = { selectedIndex = it },
        onAnswerChange = { onAnswerChange(task.taskId, it) },
        onRequestSubmit = { confirmSubmit = true },
        onPauseClick = onPauseClick
    )

    if (confirmSubmit) {
        SubmitWritingDialog(
            unanswered = tasks.any { session.writingAnswer(it.taskId).isBlank() },
            onConfirm = {
                confirmSubmit = false
                onSubmit()
            },
            onDismiss = { confirmSubmit = false }
        )
    }
}

@Composable
private fun WritingTaskWorkspace(
    session: ExamSessionState,
    tasks: List<WritingTask>,
    selectedIndex: Int,
    task: WritingTask,
    onSelectTask: (Int) -> Unit,
    onAnswerChange: (String) -> Unit,
    onRequestSubmit: () -> Unit,
    onPauseClick: () -> Unit
) {
    val answer = session.writingAnswer(task.taskId)
    val charCount = answer.count { !it.isWhitespace() }

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        TopikMockTopBar(
            title = "쓰기 · TOPIK II",
            subtitle = "第${task.number}問 / 全${tasks.size}問",
            onBack = onPauseClick,
            actions = {
                StatusPill(
                    text = formatClock(session.writingRemainingSeconds),
                    containerColor = AppColors.AmberBg,
                    contentColor = AppColors.Amber,
                    useMonospace = true
                )
            }
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TaskTabs(
                tasks = tasks,
                selectedIndex = selectedIndex,
                answers = tasks.map { session.writingAnswer(it.taskId) },
                onSelect = onSelectTask
            )
            TaskPromptCard(task = task)
            AnswerEditor(
                answer = answer,
                charCount = charCount,
                minChars = task.minChars,
                onAnswerChange = onAnswerChange
            )
            Button(
                onClick = onRequestSubmit,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
            ) {
                Text("書き取りを提出して採点する", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "提出すると AI が内容・構成・語彙・文法を100点換算で評価し、各問の配点に変換します。",
                fontSize = 11.sp,
                color = AppColors.TextMuted
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TaskTabs(tasks: List<WritingTask>, selectedIndex: Int, answers: List<String>, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        tasks.forEachIndexed { idx, task ->
            val active = idx == selectedIndex
            val done = answers.getOrElse(idx) { "" }.isNotBlank()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .background(
                        if (active) AppColors.PrimaryBg else AppColors.Surface,
                        RoundedCornerShape(12.dp)
                    )
                    .border(
                        1.dp,
                        if (active) AppColors.PrimaryBorder else AppColors.Border,
                        RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    "第${task.number}問",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (active) AppColors.PrimaryDark else AppColors.TextPrimary
                )
                Text(
                    if (done) {
                        "入力済み"
                    } else if (task.type == WritingTaskType.ARGUMENTATIVE_54) {
                        "論述"
                    } else {
                        "短文"
                    },
                    fontSize = 11.sp,
                    color = AppColors.TextMuted
                )
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tasks.indices.forEach { idx ->
            Button(
                onClick = { onSelect(idx) },
                modifier = Modifier.height(36.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (idx == selectedIndex) AppColors.Primary else AppColors.SurfaceAlt,
                    contentColor = if (idx == selectedIndex) Color.White else AppColors.TextSecondary
                )
            ) {
                Text("第${tasks[idx].number}問を編集", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun TaskPromptCard(task: WritingTask) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.Surface, RoundedCornerShape(16.dp))
            .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(task.promptKo, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp)
        Text(task.promptJa, fontSize = 12.sp, lineHeight = 18.sp, color = AppColors.TextSecondary)
        if (task.sourceText.isNotBlank()) {
            HorizontalDivider(color = AppColors.Border)
            Text("資料", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.Violet)
            Text(task.sourceText, fontSize = 13.sp, lineHeight = 21.sp)
        }
        HorizontalDivider(color = AppColors.Border)
        task.requirements.forEach { req ->
            Text("・$req", fontSize = 12.sp, lineHeight = 18.sp, color = AppColors.TextPrimary)
        }
        Text(
            "最低 ${task.minChars} 文字",
            fontSize = 11.sp,
            color = AppColors.Amber,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun AnswerEditor(answer: String, charCount: Int, minChars: Int, onAnswerChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TextField(
            value = answer,
            onValueChange = onAnswerChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp),
            placeholder = { Text("ここに韓国語で解答を書いてください…", fontSize = 13.sp, color = AppColors.TextMuted) },
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = AppColors.Surface,
                unfocusedContainerColor = AppColors.Surface,
                focusedIndicatorColor = AppColors.Primary,
                unfocusedIndicatorColor = AppColors.Border
            ),
            shape = RoundedCornerShape(14.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = "$charCount / $minChars 文字",
                fontSize = 12.sp,
                style = TabularNumberStyle,
                color = if (charCount >= minChars) AppColors.Teal else AppColors.Rose
            )
        }
    }
}

@Composable
private fun SubmitWritingDialog(unanswered: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("書き取りを提出しますか？", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                if (unanswered) {
                    "未入力の設問があります。このまま提出すると、その設問は0点になります。"
                } else {
                    "提出すると採点が始まり、問題用紙には戻れません。"
                },
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
            ) { Text("提出する") }
        },
        dismissButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.SurfaceAlt,
                    contentColor = AppColors.TextSecondary
                )
            ) { Text("戻る") }
        }
    )
}

@Composable
private fun WritingBusyOverlay(isGrading: Boolean) {
    Box(
        modifier = Modifier.fillMaxSize().background(AppColors.Background),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CircularProgressIndicator(color = AppColors.Primary)
            Text(
                if (isGrading) "AI が書き取りを採点しています…" else "書き取り問題を準備しています…",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                if (isGrading) "内容・構成・語彙・文法を評価しています。数十秒かかることがあります。" else "お題と条件を生成しています。",
                fontSize = 12.sp,
                color = AppColors.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
    }
}

@Composable
private fun WritingErrorEmptyState(errorMessage: String, onRetry: () -> Unit, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        TopikMockTopBar(title = "쓰기 · TOPIK II", subtitle = "エラー", onBack = onBack)
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(errorMessage, fontSize = 13.sp, color = AppColors.Rose, textAlign = TextAlign.Center)
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) { Text("再試行") }
            }
        }
    }
}

private fun formatClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return "%02d:%02d".format(minutes, seconds)
}
