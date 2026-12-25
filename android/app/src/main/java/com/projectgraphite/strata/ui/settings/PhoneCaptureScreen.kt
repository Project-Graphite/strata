package com.projectgraphite.strata.ui.settings

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectgraphite.strata.TransactionNotificationService
import com.projectgraphite.strata.capture.CaptureAttention
import com.projectgraphite.strata.capture.CaptureState
import com.projectgraphite.strata.capture.FinanceApps
import com.projectgraphite.strata.capture.squashed
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.Days
import com.projectgraphite.strata.model.Account
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.data
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.ConfirmSheet
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Dot
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.FormSheet
import com.projectgraphite.strata.ui.design.Gap
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Pill
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.Switch
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.LocalNavigator
import com.projectgraphite.strata.ui.Route
import com.projectgraphite.strata.ui.profile
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun messages(count: Int) = "$count message${if (count == 1) "" else "s"}"

private fun Context.openAccessSettings() = startActivity(
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(this, TransactionNotificationService::class.java).flattenToString())
    } else {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    },
)

private fun suggested(accounts: List<Account>): Pair<List<String>, Set<String>> {
    val words = accounts.flatMap { it.senders + listOfNotNull(it.name, it.institution) }.map(::squashed).filter(String::isNotEmpty)
    return accounts.flatMap { it.senders + listOfNotNull(it.institution) }.map(String::trim).filter(String::isNotEmpty).distinctBy(::squashed) to
        FinanceApps.installed(core.context).filter { app -> words.any { squashed(app.label) in it } }.map { it.packageName }.toSet()
}

@Composable
fun PhoneCaptureScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by core.capture.state.collectAsStateWithLifecycle()
    val accounts = data(Resources.accounts)
    val apps = remember { FinanceApps.installed(context) }
    var connecting by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }

    fun readTexts() = scope.launch {
        val (read, queued) = core.capture.readHistory()
        core.store.say("Checked $read texts and queued ${messages(queued)} from your senders")
    }

    val askForTexts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        core.capture.check()
        if (granted) readTexts() else core.store.say("Strata cannot read past texts without that permission")
    }
    LaunchedEffect(accounts) {
        if (accounts != null && !state.connected && state.senders.isEmpty() && state.packages.isEmpty()) withContext(Dispatchers.IO) { suggested(accounts).let { (senders, packages) -> core.capture.listenTo(senders, packages) } }
    }

    Detail("Bank messages") {
        item { Status(state) { connecting = true } }
        item { Heading("Access") }
        item {
            Panel(padding = PaddingValues(0.dp)) {
                Divided(
                    listOfNotNull<@Composable () -> Unit>(
                        {
                            Line("Notification access", subtitle = if (state.accessGranted) "On" else "Off. Needed to read messages as they arrive", subtitleColor = if (state.accessGranted) Tone.live else Tone.warn, leading = { Badge(Icons.bell) }) { context.openAccessSettings() }
                        },
                        if (state.accessGranted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null else ({
                            Line("Is the switch greyed out?", subtitle = "Open the app’s settings, tap ⋮, then “Allow restricted settings”", leading = { Badge(Icons.lock) }) {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                            }
                        }),
                    ),
                )
            }
        }
        item { Heading("Senders") }
        item { Senders(state) }
        if (apps.isNotEmpty()) {
            item { Heading("Apps") }
            item {
                Panel(padding = PaddingValues(0.dp)) {
                    Divided(
                        apps.map { app ->
                            {
                                val on = app.packageName in state.packages
                                val toggle = { core.capture.listenTo(state.senders, if (on) state.packages - app.packageName else state.packages + app.packageName) }
                                Line(app.label, subtitle = app.group, trailing = { Switch(on, { toggle() }, app.label) }) { toggle() }
                            }
                        },
                    )
                }
            }
        }
        if (state.connected) {
            item { Heading("Catch up") }
            item {
                Panel(padding = PaddingValues(0.dp)) {
                    Divided(
                        listOf(
                            {
                                Line("Read texts from the last 90 days", subtitle = "Only from your senders. Messages Strata already has are skipped", leading = { Badge(Icons.message) }) {
                                    if (state.textsGranted) readTexts() else askForTexts.launch(Manifest.permission.READ_SMS)
                                }
                            },
                            {
                                Line("Read what is in the notification shade now", leading = { Badge(Icons.refresh) }) {
                                    scope.launch(Dispatchers.IO) {
                                        core.store.say(TransactionNotificationService.readShown()?.let { (shown, queued) -> "Checked $shown notifications and queued ${messages(queued)}" } ?: "Allow notification access first")
                                    }
                                }
                            },
                        ),
                    )
                }
            }
            item { TextAction("Disconnect this phone", { leaving = true }, Modifier.padding(start = 12.dp, top = 16.dp), color = Tone.danger) }
        }
        item { Gap(8.dp) }
    }
    if (connecting) ConnectSheet { connecting = false }
    if (leaving) {
        ConfirmSheet(
            "Disconnect this phone?",
            "Strata stops reading bank messages here.${if (state.waiting > 0) " ${messages(state.waiting)} not sent yet will be deleted from this phone." else ""}",
            "Disconnect",
            { leaving = false },
        ) { core.capture.disconnect() }
    }
}

@Composable
fun CaptureNotice() {
    val navigator = LocalNavigator.current
    val attention = core.capture.state.collectAsStateWithLifecycle().value.attention ?: return
    Panel(Modifier.padding(bottom = 8.dp), PaddingValues(0.dp)) {
        Line(
            attention.title,
            subtitle = if (attention == CaptureAttention.Renew) "It ends soon" else "Bank messages are not reaching Strata",
            leading = { Glyph(Icons.message, tint = Tone.warn) },
            trailing = { Glyph(Icons.chevron, tint = Tone.faint, size = 18.dp) },
        ) { navigator.open(Route.PhoneCapture) }
    }
}

@Composable
private fun Status(state: CaptureState, onConnect: () -> Unit) = Panel(Modifier.padding(top = 8.dp)) {
    val context = LocalContext.current
    val (title, text, action) = when (state.attention) {
        CaptureAttention.Reconnect -> Triple(state.attention!!.title, "Strata stopped accepting messages from it. Confirm your password and ${if (state.waiting > 0) "the ${messages(state.waiting)} waiting here will be sent" else "it carries on where it stopped"}.", "Reconnect" to onConnect)
        CaptureAttention.Renew -> Triple(state.attention!!.title, "It ends ${Days.moment(state.expiresAt!!)}. Confirming your password renews it for 90 days.", "Renew" to onConnect)
        CaptureAttention.Access -> Triple(state.attention!!.title, "This phone is connected, but Android does not let Strata see new messages yet.", "Open settings" to { context.openAccessSettings() })
        CaptureAttention.Paused -> Triple(state.attention!!.title, "This phone is connected, but no sender or app is chosen below.", null)
        null -> if (state.connected) {
            Triple("Reading your bank messages", "New payments show up on Today, ready to confirm.", null)
        } else {
            Triple("Let your bank messages fill in Spending", "Strata reads messages from the senders and apps you choose, and nothing else. They go to your account to be confirmed; until they are sent they stay encrypted on this phone.", "Connect this phone" to onConnect)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Dot(if (state.attention != null) Tone.warn else if (state.connected) Tone.live else Tone.faint)
        Words(title, Type.heading)
    }
    Words(text, Type.small, Modifier.padding(top = 6.dp), color = Tone.soft)
    if (state.waiting > 0 && !state.needsReconnect) Words("${messages(state.waiting)} waiting to be sent.", Type.small, Modifier.padding(top = 8.dp))
    if (state.evicted > 0) Words("${messages(state.evicted)} dropped, because too many were waiting.", Type.small, Modifier.padding(top = 8.dp), color = Tone.warn)
    if (state.rejected > 0) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Words("Strata refused ${messages(state.rejected)}. ${state.lastError.orEmpty()}", Type.small, Modifier.weight(1f), color = Tone.danger)
            TextAction("Try again", core.capture::retry)
        }
    }
    if (action != null) PrimaryButton(action.first, action.second, Modifier.fillMaxWidth().padding(top = 16.dp))
}

@Composable
private fun Senders(state: CaptureState) = Panel {
    var typed by rememberSaveable { mutableStateOf("") }
    fun add() {
        val names = typed.split(',').map(String::trim).filter(String::isNotEmpty)
        if (names.isNotEmpty()) core.capture.listenTo((state.senders + names).distinctBy(::squashed), state.packages)
        typed = ""
    }
    if (state.senders.isNotEmpty()) {
        FlowRow(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.senders.forEach { sender ->
                val remove = { core.capture.listenTo(state.senders - sender, state.packages) }
                Pill(sender, onClear = remove, onClick = remove)
            }
        }
    }
    Field(
        typed,
        { typed = it },
        "Add a sender, as it shows in your messages",
        placeholder = "CIB",
        keyboard = KeyboardOptions(imeAction = ImeAction.Done, autoCorrectEnabled = false),
        actions = KeyboardActions { add() },
        trailing = { if (typed.isNotBlank()) IconAction(Icons.plus, "Add ${typed.trim()}", { add() }) },
    )
}

@Composable
private fun ConnectSheet(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val owner = profile()?.id
    val twoStep = data(Resources.twoStep)?.enabled == true
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    FormSheet("Connect this phone", "Connect", onClose, owner != null && password.isNotEmpty() && (!twoStep || code.isNotBlank()), busy, {
        busy = true
        scope.launch {
            try {
                core.capture.connect(owner!!, password, code.trim().ifEmpty { null })
                core.store.say("This phone is connected")
                onClose()
            } catch (_: IOException) {
                error = "Strata could not be reached. Check your connection and try again."
            } catch (refused: ApiException) {
                error = refused.message
            }
            busy = false
        }
    }) {
        Words("The connection can only send messages to your account. It cannot read anything, and it lasts 90 days.", Type.small, color = Tone.soft)
        LaunchedEffect(Unit) { focus.requestFocus() }
        Field(password, { password = it }, "Your password", Modifier.focusRequester(focus), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password), transformation = PasswordVisualTransformation(), error = error)
        if (twoStep) Field(code, { code = it }, "Two-step code", keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false))
    }
}
