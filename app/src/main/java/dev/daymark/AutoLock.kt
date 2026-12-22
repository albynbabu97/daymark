package dev.daymark

internal enum class AutoLock(val title: String, private val minutes: Int?) {
    IMMEDIATE("Immediately", 0),
    MINUTE("1 minute", 1),
    FIVE("5 minutes", 5),
    FIFTEEN("15 minutes", 15),
    DEVICE("When device locks", null);

    fun expired(elapsed: Long): Boolean = minutes?.let { elapsed >= it * 60000L } ?: false
}

internal val android.content.Context.autoLock: AutoLock
    get() =
        AutoLock.entries.firstOrNull { it.name == preferences.getString("autoLock", null) }
            ?: AutoLock.IMMEDIATE
