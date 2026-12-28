package com.projectgraphite.strata.updates

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import com.projectgraphite.strata.BuildConfig
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Api
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Settings
import com.projectgraphite.strata.core.await
import com.projectgraphite.strata.core.reply
import com.projectgraphite.strata.push.Alerts
import com.projectgraphite.strata.system.Jobs
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.Request

private const val CHECKED_AT = "update_checked_at"
private const val NOTES = "update_notes"
private const val ANNOUNCED = "update_announced"
private const val BY_HAND = "update_by_hand"
private const val CHECK_HOURS = 6L

sealed interface UpdateState {
    val release: Release? get() = null

    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(override val release: Release) : UpdateState
    data class Downloading(override val release: Release, val progress: Float) : UpdateState
    data class Ready(override val release: Release) : UpdateState
    data class NeedsPermission(override val release: Release) : UpdateState
    data class Installing(override val release: Release) : UpdateState
    data class Failed(val reason: String, override val release: Release?) : UpdateState
}

class Updates(private val context: Context, private val api: Api, private val settings: Settings) {
    private val folder = File(context.cacheDir, "updates")
    private val working = Mutex()
    private val current = MutableStateFlow<UpdateState>(UpdateState.Idle)
    private val changed = MutableStateFlow(settings.text(NOTES)?.lines()?.takeIf { it.first() == BuildConfig.VERSION_NAME && settings.lastVersion != BuildConfig.VERSION_NAME }?.drop(1))
    private val client by lazy { api.client.newBuilder().apply { interceptors().clear() }.build() }
    private val silent get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context.packageManager.canRequestPackageInstalls()

    val state: StateFlow<UpdateState> = current.asStateFlow()
    val whatChanged: StateFlow<List<String>?> = changed.asStateFlow()

    fun noticed() {
        settings.lastVersion = BuildConfig.VERSION_NAME
        changed.value = null
    }

    fun replaced() {
        folder.deleteRecursively()
        if (settings.text(BY_HAND) == null) return
        settings.keep(BY_HAND, null)
        Alerts.update(context, "Updated to Strata ${BuildConfig.VERSION_NAME}", "Tap to open it")
    }

    suspend fun checkOften() {
        if (settings.text(CHECKED_AT)?.let { Duration.between(Instant.parse(it), Instant.now()).toHours() < CHECK_HOURS } != true || folder.exists()) checkQuietly()
    }

    suspend fun checkQuietly(): Boolean {
        check()
        val release = state.value.release ?: return true
        if (settings.updatesItself) {
            Jobs.update(context)
        } else if (settings.text(ANNOUNCED) != release.version) {
            settings.keep(ANNOUNCED, release.version)
            Alerts.update(context, "Strata ${release.version} is available", "Tap to see what changed and install it")
        }
        return true
    }

    suspend fun check() = working.withLock {
        val before = state.value
        if (before is UpdateState.Installing) return@withLock
        current.value = UpdateState.Checking
        current.value = try {
            val found = newestRelease(call(BuildConfig.RELEASES).reply().read(ListSerializer(GitHubRelease.serializer())), BuildConfig.VERSION_NAME)
            settings.keep(CHECKED_AT, Instant.now().toString())
            when {
                found == null -> UpdateState.UpToDate.also { folder.deleteRecursively() }
                file(found).length() == found.size -> UpdateState.Ready(found)
                else -> UpdateState.Available(found)
            }
        } catch (_: IOException) {
            if (before.release == null) UpdateState.Failed("Could not reach GitHub. Check your connection and try again.", null) else before
        } catch (error: ApiException) {
            UpdateState.Failed(if (error.status == 403 || error.status == 429) "GitHub is limiting update checks from this network. Try again in an hour." else "Could not check for updates (GitHub error ${error.status}). Try again later.", before.release)
        }
    }

    suspend fun install(byHand: Boolean = true) = working.withLock {
        val release = state.value.release ?: return@withLock
        if (byHand && !context.packageManager.canRequestPackageInstalls()) {
            current.value = UpdateState.NeedsPermission(release)
            return@withLock
        }
        withContext(Dispatchers.IO) {
            try {
                val file = download(release)
                if (byHand || silent && !core.visible.value) {
                    current.value = UpdateState.Installing(release)
                    settings.keep(NOTES, (listOf(release.version) + release.notes).joinToString("\n"))
                    settings.keep(BY_HAND, if (byHand) "yes" else null)
                    hand(file)
                } else {
                    ready(release)
                }
            } catch (error: IOException) {
                current.value = UpdateState.Failed(error.message ?: "Download interrupted. Try again.", release)
            } catch (error: ApiException) {
                current.value = UpdateState.Failed("Download failed (GitHub error ${error.status}). Try again later.", release)
            }
        }
    }

    suspend fun installQuietly(): Boolean {
        if (state.value.release == null) check()
        if (state.value.release == null) return state.value !is UpdateState.Failed
        install(byHand = false)
        return state.value is UpdateState.Installing || state.value is UpdateState.Ready && !silent
    }

    private fun ready(release: Release) {
        current.value = UpdateState.Ready(release)
        if (!core.visible.value) Alerts.update(context, "Strata ${release.version} is ready", "Tap to install it")
    }

    fun answered(intent: Intent) {
        val release = state.value.release ?: return
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                ready(release)
                if (core.visible.value) context.startActivity(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> current.value = UpdateState.Ready(release)
            else -> {
                folder.deleteRecursively()
                current.value = UpdateState.Failed(refusal(status), release)
            }
        }
    }

    private fun file(release: Release) = File(folder, "${release.version}.apk")

    private suspend fun download(release: Release): File {
        val file = file(release)
        if (file.length() == release.size && file.inputStream().use { copyChecked(it, null, release.size, release.sha256) {} }) return file
        folder.deleteRecursively()
        folder.mkdirs()
        current.value = UpdateState.Downloading(release, 0f)
        val matches = call(release.address).await().use { response ->
            if (!response.isSuccessful) response.reply()
            file.outputStream().use { output ->
                copyChecked(response.body.byteStream(), output, release.size, release.sha256) { received ->
                    val percent = received * 100 / release.size
                    if (percent / 100f != (current.value as? UpdateState.Downloading)?.progress) current.value = UpdateState.Downloading(release, percent / 100f)
                }
            }
        }
        if (!matches || !isOurs(file)) {
            folder.deleteRecursively()
            throw IOException("Strata deleted the update because it failed verification. Download it again.")
        }
        return file
    }

    @Suppress("DEPRECATION", "PackageManagerGetSignatures")
    private fun isOurs(file: File): Boolean {
        val offered = context.packageManager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES) ?: return false
        val installed = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        fun signers(info: PackageInfo) = info.signatures.orEmpty().toSet()
        return offered.packageName == context.packageName && PackageInfoCompat.getLongVersionCode(offered) > PackageInfoCompat.getLongVersionCode(installed) && signers(offered).isNotEmpty() && signers(offered) == signers(installed)
    }

    private fun hand(file: File) {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        val id = installer.createSession(
            PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(file.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            },
        )
        installer.openSession(id).use { session ->
            session.openWrite("strata.apk", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            session.commit(
                PendingIntent.getBroadcast(
                    context,
                    id,
                    Intent(context, UpdateReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
                ).intentSender,
            )
        }
    }

    private fun call(address: String) = client.newCall(Request.Builder().url(address).build())

    private fun refusal(status: Int) = when (status) {
        PackageInstaller.STATUS_FAILURE_BLOCKED -> "This phone blocked the installation."
        PackageInstaller.STATUS_FAILURE_CONFLICT -> "Another copy of Strata with a different signature is installed."
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This version does not run on this phone."
        PackageInstaller.STATUS_FAILURE_INVALID -> "The update file is invalid. Download it again."
        PackageInstaller.STATUS_FAILURE_STORAGE -> "Free up space on this phone, then try installing the update again."
        else -> "Android refused the update."
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) core.updates.replaced() else core.updates.answered(intent)
    }
}
