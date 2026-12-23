package com.projectgraphite.strata.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.push.Alerts
import com.projectgraphite.strata.push.PushMessage
import com.projectgraphite.strata.push.PushRoute
import com.projectgraphite.strata.push.alertGroups
import com.projectgraphite.strata.ui.Detail
import com.projectgraphite.strata.ui.design.Badge
import com.projectgraphite.strata.ui.design.Divided
import com.projectgraphite.strata.ui.design.Heading
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Line
import com.projectgraphite.strata.ui.design.Panel
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.Switch
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import java.io.IOException
import kotlinx.coroutines.launch

private fun Context.openAlertSettings() = startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

@Composable
fun NotificationsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val route by core.push.route.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(Alerts.allowed(context)) }
    var kinds by remember { mutableStateOf(core.push.kinds) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        if (!granted) context.openAlertSettings()
    }
    LifecycleResumeEffect(Unit) {
        allowed = Alerts.allowed(context)
        onPauseOrDispose { }
    }

    fun choose(next: Set<String>) {
        val before = kinds
        kinds = next
        scope.launch {
            try {
                core.push.choose(next)
            } catch (_: IOException) {
                kinds = before
                core.store.say("You are offline, so the notifications did not change")
            } catch (error: ApiException) {
                kinds = before
                core.store.say("The notifications did not change. ${error.message}")
            }
        }
    }

    Detail("Notifications") {
        if (!allowed) {
            item {
                Panel(Modifier.padding(top = 8.dp)) {
                    Words("Notifications are off", Type.heading)
                    Words("Android does not let Strata show any yet, so due tasks, events and payments stay silent.", Type.small, Modifier.padding(top = 6.dp), color = Tone.soft)
                    PrimaryButton("Allow notifications", {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else context.openAlertSettings()
                    }, Modifier.fillMaxWidth().padding(top = 16.dp))
                }
            }
        }
        item { Heading("This phone") }
        item {
            Panel(padding = PaddingValues(0.dp)) {
                Divided(
                    listOf(
                        {
                            Line(
                                if (route == PushRoute.Instant) "They arrive at once" else "Checked every 30 minutes",
                                subtitle = if (route == PushRoute.Instant) "Sent encrypted through Google; only this phone can read them" else "Google’s push service has not answered on this phone, so Strata looks for news itself",
                                leading = { Badge(Icons.bell, if (route == PushRoute.Instant) Tone.live else Tone.warn) },
                            )
                        },
                        { Line("Show a test notification", leading = { Badge(Icons.message) }) { Alerts.show(context, PushMessage(title = "Notifications work on this phone")) } },
                        { Line("Sounds and importance", subtitle = "In Android’s settings, for each group below", leading = { Badge(Icons.settings) }) { context.openAlertSettings() } },
                    ),
                )
            }
        }
        alertGroups.forEach { group ->
            item(group.id) { Heading(group.label) }
            item("${group.id}-kinds") {
                Panel(padding = PaddingValues(0.dp)) {
                    Divided(
                        group.kinds.map { (kind, label) ->
                            {
                                val toggle = { choose(if (kind in kinds) kinds - kind else kinds + kind) }
                                Line(label, trailing = { Switch(kind in kinds, { toggle() }, label) }) { toggle() }
                            }
                        },
                    )
                }
            }
        }
    }
}
