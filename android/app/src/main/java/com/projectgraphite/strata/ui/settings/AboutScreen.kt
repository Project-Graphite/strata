package com.projectgraphite.strata.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectgraphite.strata.BuildConfig
import com.projectgraphite.strata.core
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.browse
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Dot
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Meter
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Sheet
import com.projectgraphite.strata.ui.design.Switch
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.updates.UpdateState
import kotlinx.coroutines.launch

private const val REPOSITORY = "https://github.com/Project-Graphite/strata"
private const val APACHE = "Apache License 2.0"

private val credits = listOf(
    Triple("AndroidX and Jetpack Compose", APACHE, "https://github.com/androidx/androidx"),
    Triple("Kotlin, coroutines and serialization", APACHE, "https://github.com/JetBrains/kotlin"),
    Triple("OkHttp and Okio", APACHE, "https://github.com/square/okhttp"),
    Triple("Tink", APACHE, "https://github.com/tink-crypto/tink-java"),
    Triple("UnifiedPush embedded FCM distributor", "LGPL 2.1. The reference for web push through Google Play services; none of its code is included", "https://github.com/UnifiedPush/android-embedded_fcm_distributor"),
)

private fun megabytes(bytes: Long) = "%.1f MB".format(bytes / 1_048_576.0)

fun headline(state: UpdateState): String = when (state) {
    UpdateState.Idle, UpdateState.UpToDate -> "Strata is up to date"
    UpdateState.Checking -> "Checking for updates…"
    is UpdateState.Available -> "Strata ${state.release.version} is available"
    is UpdateState.Downloading -> "Downloading ${state.release.version}"
    is UpdateState.Ready, is UpdateState.NeedsPermission -> "Strata ${state.release?.version} is ready to install"
    is UpdateState.Installing -> "Installing ${state.release.version}…"
    is UpdateState.Failed -> if (state.release == null) "Could not check for updates" else "The update did not install"
}

@Composable
fun UpdateNotice() {
    val navigator = LocalNavigator.current
    val state by core.updates.state.collectAsStateWithLifecycle()
    val changed by core.updates.whatChanged.collectAsStateWithLifecycle()
    if (state.release == null && changed == null) return
    Panel(padding = PaddingValues(0.dp)) {
        Line(
            if (state.release == null) "Strata was updated to ${BuildConfig.VERSION_NAME}" else headline(state),
            subtitle = if (state.release == null) "See what changed" else null,
            leading = { Glyph(Icons.sparkle, tint = Tone.live) },
            trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) },
        ) { navigator.open(Route.About) }
    }
}

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    var updatesItself by remember { mutableStateOf(core.settings.updatesItself) }
    var showCredits by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (core.updates.state.value == UpdateState.Idle) core.updates.check() }
    Detail("About Strata") {
        item { UpdatePanel(Modifier.padding(top = 8.dp)) }
        item {
            val toggle = {
                updatesItself = !updatesItself
                core.settings.updatesItself = updatesItself
            }
            Panel(Modifier.padding(top = 12.dp), PaddingValues(0.dp)) {
                Line("Automatic updates", subtitle = "Installs on Wi-Fi while you are not using Strata", trailing = { Switch(updatesItself, { toggle() }, "Automatic updates") }) { toggle() }
            }
        }
        item { Heading("More") }
        item {
            Panel(padding = PaddingValues(0.dp)) {
                Divided(
                    listOf(
                        { Line("All releases", leading = { Badge(Icons.list) }) { context.browse("$REPOSITORY/releases") } },
                        { Line("Report a problem", leading = { Badge(Icons.flag) }) { context.browse("$REPOSITORY/issues/new") } },
                        { Line("Privacy", leading = { Badge(Icons.lock) }) { context.browse("/privacy") } },
                        { Line("Terms", leading = { Badge(Icons.page) }) { context.browse("/terms") } },
                        { Line("Licences", subtitle = "Strata is open source under the MIT licence", leading = { Badge(Icons.file) }) { showCredits = true } },
                    ),
                )
            }
        }
    }
    if (showCredits) {
        Sheet({ showCredits = false }, "Licences") {
            Line("Strata", subtitle = "MIT licence") { context.browse("$REPOSITORY/blob/main/LICENSE") }
            credits.forEach { (name, licence, address) -> Line(name, subtitle = licence) { context.browse(address) } }
            Line("Read the $APACHE") { context.browse("https://www.apache.org/licenses/LICENSE-2.0") }
        }
    }
}

@Composable
fun UpdatePanel(modifier: Modifier = Modifier) = Panel(modifier) {
    val context = LocalContext.current
    val state by core.updates.state.collectAsStateWithLifecycle()
    val changed by core.updates.whatChanged.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        if (core.updates.state.value is UpdateState.NeedsPermission && context.packageManager.canRequestPackageInstalls()) core.scope.launch { core.updates.install() }
        onPauseOrDispose { }
    }
    DisposableEffect(Unit) { onDispose(core.updates::noticed) }
    Words(headline(state), Type.heading, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    Words(
        when (val now = state) {
            is UpdateState.Downloading -> "${megabytes((now.release.size * now.progress).toLong())} of ${megabytes(now.release.size)}"
            is UpdateState.Failed -> now.reason
            is UpdateState.NeedsPermission -> "To let Strata install updates, turn on “Allow from this source” in Android settings, then return here."
            is UpdateState.Installing -> "Strata closes briefly while Android installs the update."
            else -> "You have ${BuildConfig.VERSION_NAME}${now.release?.let { " · ${megabytes(it.size)}" }.orEmpty()}"
        },
        Type.small,
        Modifier.padding(top = 4.dp),
        color = if (state is UpdateState.Failed) Tone.danger else Tone.muted,
    )
    (state as? UpdateState.Downloading)?.let { Meter(it.progress, modifier = Modifier.padding(top = 14.dp)) }
    (state.release?.notes ?: changed)?.takeIf { it.isNotEmpty() }?.let { notes ->
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Words(if (state.release == null) "What changed" else "What is new", Type.label)
            notes.forEach { note ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.padding(top = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) { Dot(Tone.faint, 5.dp) }
                    Words(note, Type.small, color = Tone.soft)
                }
            }
        }
    }
    val button = Modifier.fillMaxWidth().padding(top = 16.dp)
    when (state) {
        is UpdateState.Available -> PrimaryButton("Download and install", { core.scope.launch { core.updates.install() } }, button)
        is UpdateState.Ready -> PrimaryButton("Install now", { core.scope.launch { core.updates.install() } }, button)
        is UpdateState.NeedsPermission -> PrimaryButton("Allow updates", { context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))) }, button)
        is UpdateState.Failed -> QuietButton("Try again", { core.scope.launch { if (state.release == null) core.updates.check() else core.updates.install() } }, button)
        UpdateState.Idle, UpdateState.UpToDate -> QuietButton("Check for updates", { core.scope.launch { core.updates.check() } }, button)
        UpdateState.Checking, is UpdateState.Downloading, is UpdateState.Installing -> Unit
    }
}
