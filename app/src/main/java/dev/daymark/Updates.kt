package dev.daymark

import android.content.*
import android.content.pm.*
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import org.json.JSONObject

private const val repo = "albynbabu97/daymark"

internal fun newer(tag: String, installed: String): Boolean {
    if (!tag.matches(Regex("v[0-9]+[.][0-9]+[.][0-9]+"))) return false
    val current = installed.split(".").map { it.toIntOrNull() ?: return false }
    if (current.size != 3) return false
    tag.drop(1).split(".").forEachIndexed { i, part ->
        val n = part.toIntOrNull() ?: return false
        if (n != current[i]) return n > current[i]
    }
    return false
}

private fun <T> fetch(url: String, read: (java.io.InputStream) -> T): T {
    val c = URL(url).openConnection() as HttpsURLConnection
    c.connectTimeout = 15000
    c.readTimeout = 30000
    c.setRequestProperty("User-Agent", "Daymark-Android")
    try {
        check(c.responseCode == 200)
        return c.inputStream.use(read)
    } finally {
        c.disconnect()
    }
}

private fun latest(current: String): String? {
    val data =
        fetch("https://api.github.com/repos/$repo/releases/latest") {
            JSONObject(it.bufferedReader().readText())
        }
    val tag = data.getString("tag_name")
    if (data.getBoolean("prerelease") || data.getBoolean("draft") || !newer(tag, current))
        return null
    val assets = data.getJSONArray("assets")
    check(
        (0 until assets.length()).any {
            assets.getJSONObject(it).getString("name") == "Daymark-$tag.apk"
        }
    )
    return tag
}

@Suppress("DEPRECATION")
private fun Context.verified(file: File, tag: String): Boolean {
    val old = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
    val apk =
        packageManager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)
            ?: return false
    return validUpdate(old, apk, tag)
}

@Suppress("DEPRECATION")
internal fun validUpdate(old: PackageInfo, apk: PackageInfo, tag: String): Boolean {
    val certs = old.signatures ?: return false
    return apk.packageName == old.packageName &&
        apk.versionName == tag.drop(1) &&
        PackageInfoCompat.getLongVersionCode(apk) > PackageInfoCompat.getLongVersionCode(old) &&
        certs.isNotEmpty() &&
        certs.contentEquals(apk.signatures)
}

@Composable
internal fun MainActivity.Updates(settings: Boolean) {
    val current = remember { packageManager.getPackageInfo(packageName, 0).versionName.orEmpty() }
    val prefs = preferences
    var automatic by remember { mutableStateOf(prefs.getBoolean("automatic", true)) }
    var tag by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun checkNow(manual: Boolean) {
        if (busy) return
        busy = true
        status = "Checking GitHub…"
        scope.launch {
            try {
                tag = withContext(Dispatchers.IO) { latest(current) }
                status = tag?.let { "$it available" } ?: "Up to date"
                prefs.edit().putLong("lastChecked", System.currentTimeMillis()).apply()
                prompt = tag != null && !manual
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status = "Couldn’t check GitHub. Try again."
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(Unit) {
        if (
            !settings &&
                automatic &&
                packageName == "dev.daymark" &&
                System.currentTimeMillis() - prefs.getLong("lastChecked", 0) > 86400000L
        )
            checkNow(false)
    }
    fun install() {
        val release = tag ?: return
        if (!packageManager.canRequestPackageInstalls()) {
            status = "Allow installs from Daymark to continue."
            return
        }
        if (busy) return
        busy = true
        status = "Downloading $release…"
        scope.launch {
            try {
                val apk =
                    withContext(Dispatchers.IO) {
                        val folder = File(cacheDir, "updates").apply { mkdirs() }
                        val file = File.createTempFile("daymark-", ".apk", folder)
                        folder
                            .listFiles()
                            ?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }
                            ?.forEach { it.delete() }
                        try {
                            fetch(
                                "https://github.com/$repo/releases/download/$release/Daymark-$release.apk"
                            ) { input ->
                                file.outputStream().use { out ->
                                    val buffer = ByteArray(65536)
                                    var total = 0
                                    while (true) {
                                        ensureActive()
                                        val n = input.read(buffer)
                                        if (n < 0) break
                                        total += n
                                        require(total <= 100000000)
                                        out.write(buffer, 0, n)
                                    }
                                }
                            }
                            check(verified(file, release))
                            file
                        } catch (e: Exception) {
                            file.delete()
                            throw e
                        }
                    }
                val uri = FileProvider.getUriForFile(this@Updates, "$packageName.awards", apk)
                startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
                prompt = false
                status = "Confirm installation in Android."
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status = "Update unavailable or verification failed. Try again."
            } finally {
                busy = false
            }
        }
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            prefs.edit().remove("pendingInstall").apply()
            install()
        }
    LaunchedEffect(Unit) {
        if (!settings) {
            val pending = prefs.getString("pendingInstall", null)
            if (pending != null) {
                prefs.edit().remove("pendingInstall").apply()
                if (newer(pending, current) && packageManager.canRequestPackageInstalls()) {
                    tag = pending
                    prompt = true
                }
            }
        }
    }
    fun update() {
        if (packageManager.canRequestPackageInstalls()) install()
        else
            try {
                prefs.edit().putString("pendingInstall", tag).apply()
                permission.launch(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName"),
                    )
                )
            } catch (_: ActivityNotFoundException) {
                status = "Enable Install unknown apps for Daymark in Android Settings."
            }
    }
    if (prompt)
        AlertDialog(
            onDismissRequest = { prompt = false },
            title = { Text("Daymark $tag") },
            text = {
                Text(
                    if (busy) "Downloading and verifying…"
                    else
                        "Install the latest signed release from GitHub? Android will ask for approval. $status"
                )
            },
            confirmButton = { Button({ update() }, enabled = !busy) { Text("Update") } },
            dismissButton = { TextButton({ prompt = false }) { Text("Later") } },
        )
    if (settings)
        Panel(lilac, Modifier.fillMaxWidth()) {
            Title("Daymark $current")
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Check GitHub daily", Modifier.weight(1f))
                Switch(
                    automatic,
                    {
                        automatic = it
                        prefs.edit().putBoolean("automatic", it).apply()
                    },
                )
            }
            if (status.isNotBlank()) Caption(status)
            if (busy) LinearProgressIndicator()
            if (tag != null) Button({ update() }, enabled = !busy) { Text("Install $tag") }
            OutlinedButton({ checkNow(true) }, enabled = !busy) { Text("Check for updates") }
            ChangeLog(current)
        }
}
