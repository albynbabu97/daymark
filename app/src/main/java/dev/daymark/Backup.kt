package dev.daymark

import android.app.NotificationManager
import android.content.*
import android.net.Uri
import androidx.activity.result.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import com.google.android.gms.auth.api.identity.*
import com.google.android.gms.common.api.Scope
import com.google.gson.Gson
import java.net.*
import java.time.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.*

private data class Snapshot(
    val version: Int,
    val habits: List<Habit>,
    val marks: List<Mark>,
    val counters: List<Counter>,
)

internal suspend fun Context.snapshot(): String {
    val db = database()
    val dao = db.store()
    return db.withTransaction {
        Gson()
            .toJson(Snapshot(2, dao.habits().first(), dao.marks().first(), dao.counters().first()))
    }
}

internal suspend fun Context.restore(json: String) {
    val data = Gson().fromJson(json, Snapshot::class.java)
    require(data.version in 1..2)
    val today = LocalDate.now().toEpochDay()
    val min = LocalDate.of(1900, 1, 1).toEpochDay()
    val max = LocalDate.of(9999, 12, 31).toEpochDay()
    val ids = data.habits.map { it.id }.toSet()
    require(ids.size == data.habits.size)
    data.habits.forEach { h ->
        require(
            h.goal in 1..1000000 && (h.weekly == null || (h.weekly in 1..7 && h.slots().size == 1))
        )
        require(h.interval in 1..99 && h.start in min..max && h.name.isNotBlank())
        require(h.expiry == null || h.expiry in min..max)
        require(h.stock == null || h.stock in 0..1000000)
        require(h.baseline == null || h.baseline in 0..10000000)
        require(
            h.paused == null ||
                h.paused.split(",").all { span ->
                    span.substringBefore(":").toLongOrNull()?.let { it in min..max } == true &&
                        (span.endsWith(":") ||
                            span.substringAfter(":").toLongOrNull()?.let { it in min..max } == true)
                }
        )
        require(h.end == null || h.end in h.start..max)
        require(h.rule in listOf("Days", "Weeks", "Months", "Once"))
        require(
            h.times.isEmpty() ||
                h.slots().all { it.length == 5 && LocalTime.parse(it).toString() == it }
        )
    }
    require(
        data.marks.all {
            it.habit in ids &&
                it.status in listOf("Done", "Missed", "Partial", "Frozen") &&
                (it.amount == null || it.amount in 0..1000000) &&
                it.day in min..max
        }
    )
    require(data.counters.all { it.since in min..today && it.name.isNotBlank() })
    val db = database()
    db.withTransaction {
        with(db.store()) {
            clearMarks()
            clearCounters()
            clearHabits()
            data.habits.forEach { save(it) }
            data.marks.forEach { save(it) }
            data.counters.forEach { save(it) }
        }
    }
    getSystemService(NotificationManager::class.java).cancelAll()
    refresh(history())
}

private class Drive(val token: String) {
    private val boundary = "daymark_" + java.util.UUID.randomUUID()

    private fun request(path: String, body: String? = null): String {
        val connection =
            URL("https://www.googleapis.com/" + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "multipart/related; boundary=$boundary",
                )
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            check(connection.responseCode in 200..299) {
                "Drive returned HTTP ${connection.responseCode}"
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    fun upload(json: String) {
        val metadata = """{"name":"daymark.json","parents":["appDataFolder"]}"""
        val header = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
        request(
            "upload/drive/v3/files?uploadType=multipart",
            header + metadata + "\r\n" + header + json + "\r\n--$boundary--\r\n",
        )
    }

    fun download(): String {
        val files =
            JSONObject(
                    request(
                        "drive/v3/files?spaces=appDataFolder&orderBy=createdTime%20desc&pageSize=1&q=name%3D%27daymark.json%27%20and%20trashed%3Dfalse"
                    )
                )
                .getJSONArray("files")
        check(files.length() > 0) { "No Daymark backup found" }
        return request("drive/v3/files/" + files.getJSONObject(0).getString("id") + "?alt=media")
    }
}

class Backups(private val a: MainActivity) {
    private val client by lazy { Identity.getAuthorizationClient(a) }
    var reading = false
    var busy by mutableStateOf(false)

    private fun error(e: Exception) {
        busy = false
        a.toast("Backup failed. " + (e.message?.take(90) ?: "Check access and try again."))
    }

    private fun transfer(read: Boolean, uri: Uri? = null, token: String? = null) {
        busy = true
        a.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val drive = token?.let { Drive(it) }
                    if (read) {
                        val json =
                            drive?.download()
                                ?: a.contentResolver.openInputStream(uri!!)!!.bufferedReader().use {
                                    it.readText()
                                }
                        a.restore(json)
                    } else {
                        val json = a.snapshot()
                        if (drive != null) drive.upload(json)
                        else
                            a.contentResolver.openOutputStream(uri!!, "wt")!!.bufferedWriter().use {
                                it.write(json)
                            }
                    }
                }
                a.toast(if (read) "Backup restored" else "Backup saved")
            } catch (e: Exception) {
                error(e)
            } finally {
                busy = false
            }
        }
    }

    val export =
        a.registerForActivityResult(CreateDocument("application/json")) {
            it?.let { transfer(false, it) }
        }
    val importFile = a.registerForActivityResult(OpenDocument()) { it?.let { transfer(true, it) } }
    private val auth =
        a.registerForActivityResult(StartIntentSenderForResult()) {
            try {
                if (it.resultCode == android.app.Activity.RESULT_OK)
                    transfer(
                        reading,
                        token =
                            checkNotNull(
                                client.getAuthorizationResultFromIntent(it.data).accessToken
                            ),
                    )
                else busy = false
            } catch (e: Exception) {
                error(e)
            }
        }

    fun drive(read: Boolean) {
        reading = read
        busy = true
        val request =
            AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))
                .build()
        client
            .authorize(request)
            .addOnSuccessListener {
                try {
                    if (it.hasResolution())
                        auth.launch(IntentSenderRequest.Builder(it.pendingIntent!!).build())
                    else transfer(read, token = checkNotNull(it.accessToken))
                } catch (e: Exception) {
                    error(e)
                }
            }
            .addOnFailureListener { error(it) }
    }
}

@Composable
fun MainActivity.Settings(
    light: Boolean,
    changeTheme: (Boolean) -> Unit,
    history: History,
    now: LocalDateTime,
) {
    Panel(orange, Modifier.fillMaxWidth()) {
        Title("Appearance")
        Caption("Theme for Daymark and home widgets")
        Choices(listOf("Dark", "Light"), if (light) "Light" else "Dark") {
            changeTheme(it == "Light")
        }
    }
    ReminderSettings(history, now)
    var lock by remember { mutableStateOf(locked) }
    var restore by remember { mutableStateOf("") }
    Panel(lilac, Modifier.fillMaxWidth()) {
        Title("Privacy")
        Caption("Protect Daymark with biometrics and hide reminder details.")
        var delay by remember { mutableStateOf(autoLock) }
        if (lock) {
            Title("Auto-lock")
            Caption(
                when (delay) {
                    AutoLock.DEVICE ->
                        "Stay unlocked while switching apps. Lock when the screen turns off."
                    AutoLock.IMMEDIATE -> "Lock as soon as Daymark goes into the background."
                    else -> "Lock after ${delay.title} away, including time with the screen off."
                }
            )
            Column {
                AutoLock.entries.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(
                                delay == option,
                                role = androidx.compose.ui.semantics.Role.RadioButton,
                            ) {
                                delay = option
                                preferences.edit().putString("autoLock", option.name).apply()
                            }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(delay == option, null)
                        Spacer(Modifier.width(12.dp))
                        Text(option.title)
                    }
                }
            }
        }
        Button({
            authenticate {
                lock = !lock
                session.authenticated.value = lock
                preferences.edit().putBoolean("lock", lock).apply()
                updateRecentsPrivacy()
                getSystemService(NotificationManager::class.java).cancelAll()
                lifecycleScope.launch(Dispatchers.IO) { refresh(history()) }
            }
        }) {
            Text(if (lock) "Disable biometric lock" else "Enable biometric lock")
        }
    }
    if (lock) {
        var mode by remember { mutableStateOf(widgetMode) }
        Panel(mint, Modifier.fillMaxWidth()) {
            Title("Home screen widgets")
            Choices(listOf("Summary", "Full", "Private"), mode) { choice ->
                mode = choice
                preferences.edit().putString("widgetMode", choice).apply()
                lifecycleScope.launch(Dispatchers.IO) { updateWidgets(history()) }
            }
            Caption(
                when (mode) {
                    "Full" ->
                        "Anyone with access to your home screen can see names and check off habits."
                    "Private" -> "Show only shortcuts to the app."
                    else ->
                        "Show progress only. Names stay hidden and check-ins require unlocking Daymark."
                }
            )
        }
    }
    Panel(mint, Modifier.fillMaxWidth()) {
        Title("Backups")
        Caption(
            "Files contain your history in plain JSON. Google Drive saves private snapshots in app data."
        )
        if (backups.busy) LinearProgressIndicator()
        else {
            Button({ backups.export.launch("Daymark-${LocalDate.now()}.json") }) {
                Text("Save file")
            }
            Button({ backups.drive(false) }) { Text("Back up to Drive") }
            OutlinedButton({ restore = "file" }) { Text("Restore from file") }
            OutlinedButton({ restore = "Drive" }) { Text("Restore latest from Drive") }
        }
    }
    Updates(true)
    if (restore != "")
        Sheet("Replace all data?", { restore = "" }) {
            Text("This overwrites your habits, streaks and check-ins with the $restore backup.")
            Button({
                if (restore == "file")
                    backups.importFile.launch(arrayOf("application/json", "text/plain"))
                else backups.drive(true)
                restore = ""
            }) {
                Text("Replace and restore")
            }
        }
}
