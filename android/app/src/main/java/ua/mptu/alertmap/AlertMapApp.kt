package ua.mptu.alertmap

import android.app.Application
import ua.mptu.alertmap.di.AppContainer
import ua.mptu.alertmap.worker.AlertCheckWorker

class AlertMapApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.createChannel()
        if (container.userPrefs.myRegionId.value != null) AlertCheckWorker.schedule(this)
    }
}
