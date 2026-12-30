package dev.daymark

import android.app.job.*
import android.content.*
import kotlinx.coroutines.*

private const val repairId = 4217

internal fun Context.ensureRecovery(needed: Boolean) {
    val jobs = getSystemService(JobScheduler::class.java)
    val pending = jobs.getPendingJob(repairId)
    if (!needed) {
        if (pending != null) jobs.cancel(repairId)
    } else if (pending == null) {
        jobs.schedule(
            JobInfo.Builder(repairId, ComponentName(this, AlarmRecovery::class.java))
                .setPeriodic(15 * 60_000L)
                .setPersisted(true)
                .build()
        )
    }
}

// An independent repair path if an OEM drops an alarm or exact alarm access changes.
class AlarmRecovery : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work =
            CoroutineScope(Dispatchers.Main).launch {
                try {
                    withContext(Dispatchers.IO) { refresh(history()) }
                } finally {
                    if (isActive) jobFinished(params, false)
                }
            }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return false
    }
}
