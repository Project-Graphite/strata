package com.projectgraphite.strata

import android.app.Activity
import android.app.Application
import android.os.Bundle

class StrataApp : Application(), Application.ActivityLifecycleCallbacks {
    private var shown = 0

    override fun onCreate() {
        super.onCreate()
        core = Core(this)
        registerActivityLifecycleCallbacks(this)
        core.begin()
    }

    override fun onActivityStarted(activity: Activity) {
        core.visible.value = ++shown > 0
    }

    override fun onActivityStopped(activity: Activity) {
        core.visible.value = --shown > 0
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}

lateinit var core: Core
    private set
