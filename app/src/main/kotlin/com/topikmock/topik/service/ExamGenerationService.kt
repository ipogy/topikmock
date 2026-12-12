package com.topikmock.topik.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.topikmock.topik.notifications.AndroidExamNotifier

/** Abstraction over Android foreground service binding so generation logic stays JVM-testable. */
interface GenerationForegroundController {
    fun startOrUpdate(stepTitle: String, detail: String, percent: Int)
    fun stop()
}

/** No-op foreground controller for unit tests. */
object NoOpGenerationForegroundController : GenerationForegroundController {
    override fun startOrUpdate(stepTitle: String, detail: String, percent: Int) = Unit
    override fun stop() = Unit
}

/** Production controller that keeps [ExamGenerationService] in the foreground during AI generation. */
class AndroidGenerationForegroundController(context: Context) : GenerationForegroundController {
    private val appContext = context.applicationContext

    override fun startOrUpdate(stepTitle: String, detail: String, percent: Int) {
        val intent = Intent(appContext, ExamGenerationService::class.java).apply {
            action = ExamGenerationService.ACTION_START_OR_UPDATE
            putExtra(ExamGenerationService.EXTRA_TITLE, stepTitle)
            putExtra(ExamGenerationService.EXTRA_DETAIL, detail)
            putExtra(ExamGenerationService.EXTRA_PERCENT, percent)
        }
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }
    }

    override fun stop() {
        val intent = Intent(appContext, ExamGenerationService::class.java).apply {
            action = ExamGenerationService.ACTION_STOP
        }
        runCatching {
            appContext.stopService(intent)
        }
    }
}

/**
 * Data-sync Foreground Service keeping network requests and question/audio generation alive
 * when the user switches apps or turns off the screen.
 */
class ExamGenerationService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "模擬テストを準備中" }
        val detail = intent?.getStringExtra(EXTRA_DETAIL).orEmpty().ifBlank { "バックグラウンドで作成を継続しています" }
        val percent = intent?.getIntExtra(EXTRA_PERCENT, 0) ?: 0
        val notification = AndroidExamNotifier(applicationContext)
            .buildProgressNotification(title, detail, percent)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            AndroidExamNotifier.NOTIF_PROGRESS_ID,
            notification,
            serviceType
        )
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    companion object {
        const val ACTION_START_OR_UPDATE = "com.topikmock.topik.action.GENERATION_UPDATE"
        const val ACTION_STOP = "com.topikmock.topik.action.GENERATION_STOP"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_DETAIL = "extra_detail"
        const val EXTRA_PERCENT = "extra_percent"
    }
}
