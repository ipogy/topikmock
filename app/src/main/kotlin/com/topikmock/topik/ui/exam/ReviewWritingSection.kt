package com.topikmock.topik.ui.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topikmock.topik.domain.model.WritingGrade
import com.topikmock.topik.domain.model.WritingTask
import com.topikmock.topik.ui.components.StatusPill
import com.topikmock.topik.ui.theme.AppColors

@Composable
internal fun ReviewWritingSection(
    tasks: List<WritingTask>,
    answers: Map<String, String>,
    grades: Map<String, WritingGrade>,
    isBusy: Boolean,
    onRegrade: (String) -> Unit
) {
    if (tasks.isEmpty()) {
        Text("書写の問題がありません。", fontSize = 13.sp, color = AppColors.TextMuted)
        return
    }
    tasks.forEach { task ->
        ReviewWritingTaskCard(
            task = task,
            userAnswer = answers[task.taskId].orEmpty(),
            grade = grades[task.taskId],
            isBusy = isBusy,
            onRegrade = { onRegrade(task.taskId) }
        )
    }
}

@Composable
private fun ReviewWritingTaskCard(
    task: WritingTask,
    userAnswer: String,
    grade: WritingGrade?,
    isBusy: Boolean,
    onRegrade: () -> Unit
) {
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
                Text(task.part.labelJa, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.Violet)
                StatusPill(
                    text = if (grade != null) "${grade.score} / 100" else "未採点",
                    containerColor = AppColors.VioletBg,
                    contentColor = AppColors.Violet,
                    useMonospace = true
                )
            }
            Text(task.promptKo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(task.promptJa, fontSize = 12.sp, color = AppColors.TextSecondary)
            HorizontalDivider(color = AppColors.Border)
            Text("あなたの解答", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(userAnswer.ifBlank { "（未入力）" }, fontSize = 13.sp, lineHeight = 20.sp)
            if (grade != null) {
                WritingGradeDetails(grade = grade)
            } else if (task.referenceAnswer.isNotBlank()) {
                Text("参考解答", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(task.referenceAnswer, fontSize = 12.sp, lineHeight = 19.sp)
            }
            OutlinedButton(
                onClick = onRegrade,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("AI で再採点する", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun WritingGradeDetails(grade: WritingGrade) {
    HorizontalDivider(color = AppColors.Border)
    Text("講評", fontSize = 12.sp, fontWeight = FontWeight.Bold)
    Text(grade.feedbackJa, fontSize = 12.sp, lineHeight = 18.sp, color = AppColors.TextSecondary)
    grade.strengthsJa.forEach { s ->
        Text("+ $s", fontSize = 12.sp, color = AppColors.Teal)
    }
    grade.improvementsJa.forEach { imp ->
        Text("- $imp", fontSize = 12.sp, color = AppColors.Amber)
    }
    if (grade.correctedText.isNotBlank()) {
        Text("添削文", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(grade.correctedText, fontSize = 12.sp, lineHeight = 19.sp)
    }
    if (grade.modelAnswer.isNotBlank()) {
        Text("模範解答", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(grade.modelAnswer, fontSize = 12.sp, lineHeight = 19.sp, color = AppColors.PrimaryDark)
    }
}
