package com.forexnews.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.notify.NotificationWorker
import com.forexnews.app.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ForexNewsApp : Application(), Application.ActivityLifecycleCallbacks {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        ServiceLocator.init(this)
        instance = this
        registerActivityLifecycleCallbacks(this)

        Notifier.createChannels(this)
        NotificationWorker.enqueue(this)

        // Warm the cache and make sure alarms survive process death.
        appScope.launch {
            runCatching { ServiceLocator.calendar.refresh() }
            runCatching { ServiceLocator.scheduler.rescheduleAll() }
        }
    }

    override fun onActivityResumed(activity: Activity) {
        currentActivity = activity
    }

    override fun onActivityPaused(activity: Activity) {
        if (currentActivity === activity) currentActivity = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit

    companion object {
        @Volatile
        var currentActivity: Activity? = null

        @Volatile
        lateinit var instance: ForexNewsApp
            private set
    }
}
