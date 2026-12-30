package com.dropfast.android.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class UpdateCheckJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeCheck: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        activeCheck?.cancel()
        activeCheck = serviceScope.launch {
            var retry = false
            try {
                UpdateChecker.checkLatest()
                    .onSuccess { upd ->
                        if (upd != null) {
                            UpdateChecker.notifyUpdateAvailable(applicationContext, upd)
                        }
                    }
                    .onFailure {
                        retry = true
                    }
            } finally {
                jobFinished(params, retry)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeCheck?.cancel()
        return true
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val JOB_ID = 4402
        const val INTERVAL_MS = 15L * 60L * 1000L
        const val FLEX_MS = 5L * 60L * 1000L

        fun schedule(context: Context) {
            runCatching {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                if (scheduler.getPendingJob(JOB_ID) != null) return
                val component = ComponentName(context, UpdateCheckJobService::class.java)
                val job = JobInfo.Builder(JOB_ID, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(INTERVAL_MS, FLEX_MS)
                    .setPersisted(true)
                    .build()
                scheduler.schedule(job)
            }
        }
    }
}
