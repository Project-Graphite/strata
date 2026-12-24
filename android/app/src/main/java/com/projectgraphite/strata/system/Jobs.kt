package com.projectgraphite.strata.system

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.ApiException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

object Jobs {
    const val REFRESH = 1
    const val SEND = 2
    const val CAPTURES = 3
    const val UPDATE_CHECK = 4
    const val UPDATE = 5
    const val CATCH_UP = 6

    fun keepRunning(context: Context) {
        repeating(context, REFRESH, if (core.push.registered) TimeUnit.HOURS.toMillis(3) else TimeUnit.MINUTES.toMillis(30))
        repeating(context, UPDATE_CHECK, TimeUnit.HOURS.toMillis(12))
    }

    fun send(context: Context) = once(context, SEND, urgent = true)

    fun sendCaptures(context: Context) = once(context, CAPTURES, urgent = true)

    fun catchUp(context: Context) = once(context, CATCH_UP, urgent = true)

    fun update(context: Context) = once(context, UPDATE, JobInfo.NETWORK_TYPE_UNMETERED)

    private fun once(context: Context, id: Int, network: Int = JobInfo.NETWORK_TYPE_ANY, urgent: Boolean = false) {
        scheduler(context).schedule(
            job(context, id, network)
                .setBackoffCriteria(if (urgent) 30_000 else TimeUnit.MINUTES.toMillis(10), JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .apply { if (urgent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setExpedited(true) }
                .build(),
        )
    }

    private fun repeating(context: Context, id: Int, every: Long) {
        if (scheduler(context).getPendingJob(id)?.intervalMillis != every) scheduler(context).schedule(job(context, id, JobInfo.NETWORK_TYPE_ANY).setPeriodic(every).build())
    }

    private fun job(context: Context, id: Int, network: Int) = JobInfo.Builder(id, ComponentName(context, BackgroundWork::class.java)).setRequiredNetworkType(network).setPersisted(true)

    private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)
}

class BackgroundWork : JobService() {
    private val running = HashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        running[params.jobId] = core.scope.launch {
            core.ready()
            val done = try {
                work(params.jobId)
            } catch (_: IOException) {
                false
            } catch (error: ApiException) {
                !error.retryLater
            }
            jobFinished(params, !done)
        }.apply { invokeOnCompletion { if (it != null && it !is CancellationException) jobFinished(params, true) } }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return true
    }

    private suspend fun work(id: Int): Boolean = when (id) {
        Jobs.SEND -> !core.settings.signedIn || core.store.flush()
        Jobs.CAPTURES -> core.capture.send()
        Jobs.UPDATE_CHECK -> core.updates.checkQuietly()
        Jobs.UPDATE -> core.updates.installQuietly()
        else -> {
            if (core.settings.signedIn) {
                core.sync.once()
                core.push.begin()
                core.push.catchUp()
                TodayWidget.refresh(this)
            }
            true
        }
    }
}
