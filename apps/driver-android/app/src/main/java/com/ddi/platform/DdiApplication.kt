package com.ddi.platform

import android.app.Application
import com.ddi.platform.core.di.AppContainer
import com.ddi.platform.core.sync.SyncScheduler

class DdiApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        SyncScheduler.schedulePeriodic(this)
    }
}
