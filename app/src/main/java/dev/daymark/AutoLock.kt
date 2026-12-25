package dev.daymark

internal enum class AutoLock(val title: String, private val minutes: Int?) {
    IMMEDIATE("Immediately", 0),
    MINUTE("1 minute", 1),
    FIVE("5 minutes", 5),
    FIFTEEN("15 minutes", 15),
    DEVICE("When device locks", null);

    val timed
        get() = minutes != null && minutes > 0

    fun expired(elapsed: Long): Boolean = minutes?.let { elapsed >= it * 60000L } ?: false
}

internal val android.content.Context.autoLock: AutoLock
    get() =
        AutoLock.entries.firstOrNull { it.name == preferences.getString("autoLock", null) }
            ?: AutoLock.IMMEDIATE

// Session state is never written to a Bundle or disk. A new process always starts locked.
class DaymarkApp : android.app.Application() {
    internal val authenticated = androidx.compose.runtime.mutableStateOf(false)
    private var departure: Long? = null

    override fun onCreate() {
        super.onCreate()
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            object : android.content.BroadcastReceiver() {
                override fun onReceive(
                    context: android.content.Context,
                    intent: android.content.Intent,
                ) {
                    if (intent.action == android.content.Intent.ACTION_SCREEN_OFF)
                        if (autoLock.timed) leaving() else authenticated.value = false
                }
            },
            android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    internal fun returning() {
        val elapsed = departure?.let { android.os.SystemClock.elapsedRealtime() - it }
        if (
            locked &&
                ((autoLock == AutoLock.DEVICE &&
                    getSystemService(android.app.KeyguardManager::class.java).isDeviceLocked) ||
                    (elapsed != null && autoLock.expired(elapsed)))
        )
            authenticated.value = false
        departure = null
    }

    internal fun leaving() {
        if (departure == null) departure = android.os.SystemClock.elapsedRealtime()
        if (autoLock == AutoLock.IMMEDIATE) authenticated.value = false
    }
}

internal class ExitPresses {
    private var first: Long? = null

    fun reset() {
        first = null
    }

    fun confirm(now: Long): Boolean {
        val confirmed = first?.let { now - it in 0..2000 } == true
        first = if (confirmed) null else now
        return confirmed
    }
}
