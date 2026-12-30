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
    private val running = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        if (params.jobId == probeJob) {
            deliverProbe(params.extras.getLong("due"), "Backup job")
            return false
        }
        running[params.jobId] =
            CoroutineScope(Dispatchers.Main).launch {
                try {
                    withContext(Dispatchers.IO) {
                        val data = history()
                        if (params.jobId == nextJob) reconcile(data) else refresh(data)
                    }
                } finally {
                    if (isActive) {
                        running.remove(params.jobId)
                        jobFinished(params, false)
                    }
                }
            }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return false
    }
}

internal const val probeJob = 4218
internal const val nextJob = 4219

// Use separate jobs for the test and next real slot. Repeated refreshes must not
// keep pushing the deadline out, especially on phones without exact alarm access.
internal fun Context.armBackup(id: Int, due: Long): Boolean {
    val scheduler = getSystemService(JobScheduler::class.java)
    val existing = scheduler.getPendingJob(id)
    if (existing?.extras?.getLong("due") == due) return true
    val delay = (due - System.currentTimeMillis()).coerceAtLeast(0)
    val details = android.os.PersistableBundle().apply { putLong("due", due) }
    val job =
        JobInfo.Builder(id, ComponentName(this, AlarmRecovery::class.java))
            .setExtras(details)
            .setMinimumLatency(delay)
            .setOverrideDeadline(delay + 5000)
            .build()
    return scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
}
