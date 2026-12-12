package com.topikmock.topik.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.topikmock.topik.MainActivity
import com.topikmock.topik.R
import com.topikmock.topik.domain.gateway.ExamNotifier

/**
 * Android notification helper ensuring all TopikMock notifications use
 * [R.drawable.ic_notification] and [R.color.notification_accent] in status bar & drawer.
 */
class AndroidExamNotifier(private val context: Context) : ExamNotifier {
    private val appContext = context.applicationContext

    override fun createChannels() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS_ID,
            "模擬テスト進行・音声再生",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "問題の準備状況と音声の再生状態を表示します"
            setShowBadge(false)
        }
        val summaryChannel = NotificationChannel(
            CHANNEL_ALERT_ID,
            "スコア結果・復習アラート",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "模試のスコア結果や中断したテストの案内を表示します"
        }
        manager.createNotificationChannel(progressChannel)
        manager.createNotificationChannel(summaryChannel)
    }

    fun buildProgressNotification(stepTitle: String, detail: String, percent: Int): android.app.Notification {
        createChannels()
        return baseBuilder(CHANNEL_PROGRESS_ID, stepTitle, detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(MAX_PERCENT, percent.coerceIn(0, MAX_PERCENT), false)
            .build()
    }

    override fun showGenerationProgress(stepTitle: String, detail: String, percent: Int) {
        val notification = buildProgressNotification(stepTitle, detail, percent)
        postIfPermitted(NOTIF_PROGRESS_ID, notification)
    }

    override fun showGenerationReady(title: String, detail: String) {
        clearOngoingExamNotifications()
        val notification = baseBuilder(CHANNEL_ALERT_ID, title, detail)
            .setAutoCancel(true)
            .build()
        postIfPermitted(NOTIF_RESULT_ID, notification)
    }

    override fun showListeningPlayback(partLabel: String, detailLabel: String, isPlaying: Boolean) {
        val statusText = if (isPlaying) detailLabel.ifBlank { "リスニング進行中" } else "一時停止中"
        val notification = baseBuilder(CHANNEL_PROGRESS_ID, "Listening · $partLabel", statusText)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .build()
        postIfPermitted(NOTIF_PROGRESS_ID, notification)
    }

    override fun showPausedSession(sessionTitle: String) {
        val notification = baseBuilder(
            CHANNEL_ALERT_ID,
            "模試を中断保存しました",
            "$sessionTitle はホーム画面からいつでも再開できます"
        )
            .setAutoCancel(true)
            .build()
        postIfPermitted(NOTIF_RESULT_ID, notification)
    }

    override fun showExamCompleted(totalScore: Int, listeningScore: Int, readingScore: Int) {
        clearOngoingExamNotifications()
        val notification = baseBuilder(
            CHANNEL_ALERT_ID,
            "模試完了 · 推定スコア $totalScore 点",
            "듣기 $listeningScore / 읽기 $readingScore — タップして解説・復習へ"
        )
            .setAutoCancel(true)
            .build()
        postIfPermitted(NOTIF_RESULT_ID, notification)
    }

    override fun showNotificationPreview(): Boolean {
        createChannels()
        val notification = baseBuilder(
            CHANNEL_ALERT_ID,
            "TopikMock お知らせ通知テスト",
            "問題の作成完了や模試の結果をこの通知でお知らせします"
        )
            .setAutoCancel(true)
            .build()
        return postIfPermitted(NOTIF_PREVIEW_ID, notification)
    }

    override fun clearOngoingExamNotifications() {
        NotificationManagerCompat.from(appContext).cancel(NOTIF_PROGRESS_ID)
    }

    private fun baseBuilder(channelId: String, title: String, content: String): NotificationCompat.Builder {
        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
    }

    private fun postIfPermitted(id: Int, notification: android.app.Notification): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        return if (granted && NotificationManagerCompat.from(appContext).areNotificationsEnabled()) {
            NotificationManagerCompat.from(appContext).notify(id, notification)
            true
        } else {
            false
        }
    }

    companion object {
        private const val CHANNEL_PROGRESS_ID = "topikmock_exam_progress"
        private const val CHANNEL_ALERT_ID = "topikmock_study_alert"
        const val NOTIF_PROGRESS_ID = 1001
        private const val NOTIF_RESULT_ID = 1002
        private const val NOTIF_PREVIEW_ID = 1003
        private const val MAX_PERCENT = 100
    }
}
