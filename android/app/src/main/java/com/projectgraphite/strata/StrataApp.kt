package com.projectgraphite.strata

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.projectgraphite.strata.ui.failures

class StrataApp : Application(), Application.ActivityLifecycleCallbacks, Thread.UncaughtExceptionHandler {
    private val system = Thread.getDefaultUncaughtExceptionHandler()!!
    private var shown = 0
    private var open: Activity? = null
    private var replacing = false

    override fun onCreate() {
        super.onCreate()
        core = Core(this)
        registerActivityLifecycleCallbacks(this)
        Thread.setDefaultUncaughtExceptionHandler(this)
        Handler(mainLooper).postAtFrontOfQueue {
            while (true) {
                try {
                    Looper.loop()
                } catch (error: Throwable) {
                    uncaughtException(mainLooper.thread, error)
                }
            }
        }
        core.begin()
    }

    override fun uncaughtException(thread: Thread, error: Throwable) {
        val activity = open
        if (thread !== mainLooper.thread) {
            core.store.say("Something in the background stopped working. Everything else still works.")
        } else if (activity == null || !replacing && !failures.isolate(error)) {
            return system.uncaughtException(thread, error)
        } else if (!replacing) {
            replacing = true
            activity.recreate()
        }
        Log.e("Strata", "Kept running after a failure on ${thread.name}", error)
    }

    override fun onActivityStarted(activity: Activity) {
        core.visible.value = ++shown > 0
    }

    override fun onActivityStopped(activity: Activity) {
        core.visible.value = --shown > 0
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        open = activity
        replacing = false
    }

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) {
        if (open === activity) open = null
    }
}

lateinit var core: Core
    private set
