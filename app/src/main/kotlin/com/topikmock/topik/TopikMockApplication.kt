package com.topikmock.topik

import android.app.Application
import com.topikmock.topik.di.AppContainer

/** Application class hosting the app-wide dependency container and notification channels. */
class TopikMockApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this).apply {
            examNotifier.createChannels()
        }
    }
}
