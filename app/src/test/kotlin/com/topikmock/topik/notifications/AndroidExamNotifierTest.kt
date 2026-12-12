package com.topikmock.topik.notifications

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.topikmock.topik.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidExamNotifierTest {
    @Test
    fun notifications_useCustomSmallIconAndAccentColor() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val manager = app.getSystemService(NotificationManager::class.java)
        val notifier = AndroidExamNotifier(app)

        val posted = notifier.showNotificationPreview()
        assertTrue(posted)

        notifier.showGenerationProgress("Unit 1 生成中", "Part 3 音声を準備しています", 60)
        notifier.showExamCompleted(815, 420, 395)

        val allPosted = Shadows.shadowOf(manager).allNotifications
        assertTrue(allPosted.isNotEmpty())
        val expectedAccent = ContextCompat.getColor(app, R.color.notification_accent)
        allPosted.forEach { notification ->
            assertEquals(R.drawable.ic_notification, notification.smallIcon.resId)
            assertEquals(expectedAccent, notification.color)
        }
    }
}
