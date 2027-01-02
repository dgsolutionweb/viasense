package com.scanner.obd.update

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.FileProvider
import com.fr3ts0n.ecu.gui.androbd.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val tag: String) : UpdateState
    data class Downloading(val tag: String, val percent: Int) : UpdateState
    data class Ready(val tag: String, val file: File) : UpdateState

    /** [tag] is set when a download failed, null when the check itself did */
    data class Failed(val tag: String?) : UpdateState
}

/**
 * Finds, downloads and hands over new versions published on GitHub. Android asks the user to
 * confirm, and refuses any APK that is not signed with the key of the installed app.
 */
object AppUpdater {
    private const val RELEASES = "https://github.com/dgsolutionweb/viasense/releases"
    private const val CHECK_INTERVAL_MS = 30 * 60_000L

    val installedVersion: String get() = BuildConfig.VERSION_NAME

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var lastCheckAt = 0L

    /** The user asked for this version: open the installer as soon as nothing is missing. */
    private var installWanted = false

    /** Quiet check when the app opens: with no internet it simply says nothing. */
    fun checkQuietly(context: Context) {
        val due = lastCheckAt == 0L || SystemClock.elapsedRealtime() - lastCheckAt > CHECK_INTERVAL_MS
        val idle = _state.value is UpdateState.Idle || _state.value is UpdateState.UpToDate || _state.value is UpdateState.Available
        if (due && idle) check(context, quiet = true)
    }

    /** What the update button does, whatever it says at the moment. */
    fun act(context: Context) {
        when (val now = _state.value) {
            is UpdateState.Available -> download(context, now.tag)
            is UpdateState.Ready -> {
                installWanted = true
                installIfWanted(context)
            }
            is UpdateState.Failed -> if (now.tag != null) download(context, now.tag) else check(context, quiet = false)
            UpdateState.Idle, UpdateState.UpToDate -> check(context, quiet = false)
            UpdateState.Checking, is UpdateState.Downloading -> Unit
        }
    }

    private fun check(context: Context, quiet: Boolean) {
        val app = context.applicationContext
        val before = _state.value
        if (!quiet) _state.value = UpdateState.Checking
        lastCheckAt = SystemClock.elapsedRealtime()
        scope.launch(Dispatchers.IO) {
            val result = try {
                val tag = latestTag()
                if (isNewerVersion(tag, installedVersion)) {
                    val file = apkFile(app, tag)
                    clearDownloads(app, keep = file)
                    if (file.exists()) UpdateState.Ready(tag, file) else UpdateState.Available(tag)
                } else {
                    clearDownloads(app, keep = null)
                    UpdateState.UpToDate
                }
            } catch (_: IOException) {
                lastCheckAt = 0L
                if (quiet) before else UpdateState.Failed(null)
            }
            // a tap during a quiet check may already have started something else
            _state.compareAndSet(if (quiet) before else UpdateState.Checking, result)
        }
    }

    private fun download(context: Context, tag: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            // the Android 6 installer cannot read our files: let the browser do it
            open(context, Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl(tag))))
            return
        }
        val app = context.applicationContext
        installWanted = true
        _state.value = UpdateState.Downloading(tag, 0)
        scope.launch(Dispatchers.IO) {
            _state.value = try {
                val file = apkFile(app, tag)
                fetch(apkUrl(tag), file) { _state.value = UpdateState.Downloading(tag, it) }
                UpdateState.Ready(tag, file)
            } catch (_: IOException) {
                UpdateState.Failed(tag)
            }
        }
    }

    /** Called when the APK is ready and when the app is back in front, e.g. from the permission screen. */
    fun installIfWanted(context: Context) {
        val ready = _state.value as? UpdateState.Ready ?: return
        if (!installWanted) return
        if (!ready.file.exists()) {
            _state.value = UpdateState.Available(ready.tag)
            return
        }
        // one try per tap: coming back without the permission must not open its screen again
        installWanted = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            installWantedAfterPermission = true
            open(context, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", ready.file)
        open(
            context,
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    private var installWantedAfterPermission = false

    fun onResume(context: Context) {
        if (installWantedAfterPermission) {
            installWantedAfterPermission = false
            installWanted = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()
        }
        installIfWanted(context)
    }

    private fun open(context: Context, intent: Intent) {
        // without this flag, leaving for the installer would shrink the app into its mini window
        intent.addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        if (!context.isActivity()) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private tailrec fun Context.isActivity(): Boolean = when (this) {
        is Activity -> true
        is ContextWrapper -> baseContext.isActivity()
        else -> false
    }

    private fun apkUrl(tag: String) = "$RELEASES/download/$tag/viasense.apk"

    private fun folder(context: Context) = File(context.cacheDir, "updates")

    private fun apkFile(context: Context, tag: String) = File(folder(context), "viasense-$tag.apk")

    private fun clearDownloads(context: Context, keep: File?) {
        folder(context).listFiles()?.filter { it != keep }?.forEach { it.delete() }
    }

    /** What every version brought, newest first, or null when it could not be read. */
    suspend fun changelog(): List<ReleaseNotes>? = withContext(Dispatchers.IO) {
        try {
            val connection = connect("$RELEASES/latest/download/changelog.json")
            try {
                if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
                parseChangelog(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    /** GitHub redirects "latest" to the newest release; unlike its API, this has no hourly limit. */
    private fun latestTag(): String {
        val connection = connect("$RELEASES/latest")
        return try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "HEAD"
            connection.responseCode
            tagFromReleaseUrl(connection.getHeaderField("Location")) ?: throw IOException("no release")
        } finally {
            connection.disconnect()
        }
    }

    /** The file only gets its final name once complete, so an existing one can be trusted. */
    private fun fetch(url: String, target: File, onPercent: (Int) -> Unit) {
        val folder = target.parentFile ?: throw IOException("no folder")
        folder.mkdirs()
        val part = File(folder, "${target.name}.part")
        val connection = connect(url)
        try {
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            val total = connection.getHeaderField("Content-Length")?.toLongOrNull() ?: throw IOException("no size")
            var done = 0L
            var shown = 0
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        val percent = (done * 100 / total).toInt()
                        if (percent != shown) {
                            shown = percent
                            onPercent(percent)
                        }
                    }
                }
            }
            if (done != total || !part.renameTo(target)) throw IOException("incomplete")
        } finally {
            connection.disconnect()
            part.delete()
        }
    }

    private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        setRequestProperty("User-Agent", "Viasense")
    }
}
