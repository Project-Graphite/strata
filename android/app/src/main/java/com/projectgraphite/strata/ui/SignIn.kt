package com.projectgraphite.strata.ui

import android.content.Intent
import android.net.Uri
import android.security.NetworkSecurityPolicy
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectgraphite.strata.R
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Api
import com.projectgraphite.strata.core.ApiException
import com.projectgraphite.strata.core.DEFAULT_SERVER
import com.projectgraphite.strata.core.Reply
import com.projectgraphite.strata.core.fields
import com.projectgraphite.strata.core.json
import com.projectgraphite.strata.core.text
import com.projectgraphite.strata.ui.design.Field
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Sheet
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.settings.UpdatePanel
import com.projectgraphite.strata.ui.settings.headline
import com.projectgraphite.strata.updates.UpdateState
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

@Composable
fun SignIn(arrived: MutableState<Intent?>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var login by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var challenge by rememberSaveable { mutableStateOf<String?>(null) }
    var linking by rememberSaveable { mutableStateOf<String?>(null) }
    var google by remember { mutableStateOf(false) }
    var server by remember { mutableStateOf(core.settings.server) }
    var editing by remember { mutableStateOf(false) }
    val update by core.updates.state.collectAsStateWithLifecycle()
    var updating by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun attempt(request: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                request()
            } catch (failure: ApiException) {
                error = failure.message
            } catch (_: IOException) {
                error = "Strata could not be reached. Check your connection."
            }
            busy = false
        }
    }

    suspend fun proceed(reply: Reply) {
        val answer = json.parseToJsonElement(reply.body)
        when {
            answer.text("accessToken") != null -> core.enter(reply)
            answer.text("challenge") != null -> challenge = answer.text("challenge")
            "twoStep" in (answer as JsonObject) -> challenge = ""
            answer.text("choose") != null -> {
                linking = answer.text("email")
                if (answer.text("choose") == "email") login = linking.orEmpty()
            }
        }
    }

    fun submit() = attempt {
        proceed(
            when {
                linking != null -> core.api.public("POST", "/auth/google/existing", if (challenge == null) fields("login" to login.trim(), "password" to password) else fields("login" to login.trim(), "password" to password, "code" to code.trim()))
                challenge != null -> core.api.public("POST", "/auth/two-step", fields("challenge" to challenge, "code" to code.trim()))
                else -> core.api.public("POST", "/auth/login", fields("login" to login.trim(), "password" to password))
            },
        )
    }

    LaunchedEffect(Unit) { if (core.updates.state.value == UpdateState.Idle) core.updates.check() }
    LaunchedEffect(server) {
        google = server == DEFAULT_SERVER && runCatching { "true" in core.api.public("GET", "/auth/google").body }.getOrDefault(false)
    }
    LaunchedEffect(arrived.value) {
        val returned = arrived.value?.data?.takeIf { it.path == GOOGLE_RETURN } ?: return@LaunchedEffect
        arrived.value = null
        core.settings.keep(GOOGLE_STATE, null)
        if (returned.getQueryParameter("code") == null) error = "Google sign-in was cancelled."
        else attempt { proceed(core.api.public("POST", "/auth/google/finish", fields("code" to returned.getQueryParameter("code"), "state" to returned.getQueryParameter("state")))) }
    }

    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (update.release != null) QuietButton(headline(update), { updating = true }, Modifier.fillMaxWidth())
            Image(painterResource(R.drawable.ic_stat_strata), null, Modifier.size(40.dp))
            Words(if (challenge != null) "Two-step sign-in" else if (linking != null) "Link Google" else "Sign in to Strata", Type.title, Modifier.padding(bottom = 4.dp))
            if (challenge != null) {
                Words("Enter the code from your authenticator app, or a recovery code.", Type.small)
                Field(code, { code = it }, "Code", Modifier.semantics { contentType = ContentType.SmsOtpCode }, keyboard = KeyboardOptions(imeAction = ImeAction.Go, autoCorrectEnabled = false), actions = KeyboardActions(onGo = { submit() }), error = error)
            } else {
                if (linking != null) Words("Sign in to your Strata account once and $linking is linked to it, so next time Google signs you straight in.", Type.small)
                Field(login, { login = it }, "Email or handle", Modifier.semantics { contentType = ContentType.Username + ContentType.EmailAddress }, keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false))
                Field(
                    password,
                    { password = it },
                    "Password",
                    Modifier.semantics { contentType = ContentType.Password },
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                    actions = KeyboardActions(onGo = { submit() }),
                    transformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                    error = error,
                    trailing = { TextAction(if (shown) "Hide" else "Show", { shown = !shown }, color = Tone.muted) },
                )
            }
            PrimaryButton(
                if (challenge != null) "Continue" else "Sign in",
                { submit() },
                Modifier.fillMaxWidth().padding(top = 4.dp),
                enabled = if (challenge != null) code.isNotBlank() else password.isNotEmpty() && login.isNotBlank(),
                busy = busy,
            )
            if (challenge != null || linking != null) {
                QuietButton("Start again", {
                    challenge = null
                    linking = null
                    code = ""
                    error = null
                }, Modifier.fillMaxWidth())
            } else {
                if (google) QuietButton("Continue with Google", {
                    attempt {
                        json.parseToJsonElement(core.api.public("POST", "/auth/google/start", fields()).body).text("url")?.let {
                            core.settings.keep(GOOGLE_STATE, Uri.parse(it).getQueryParameter("state"))
                            context.browse(it)
                        }
                    }
                }, Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextAction("Create an account", { context.browse("/register") }, color = Tone.soft)
                    TextAction("Forgot password", { context.browse("/forgot-password") }, color = Tone.soft)
                }
                TextAction(if (server == DEFAULT_SERVER) "Use another server" else "Server: ${server.substringAfter("://")}", { editing = true }, color = Tone.muted)
            }
        }
    }
    if (editing) ServerSheet(server, { editing = false }) { server = it }
    if (updating) Sheet({ updating = false }) { UpdatePanel() }
}

@Composable
private fun ServerSheet(current: String, onClose: () -> Unit, onChange: (String) -> Unit) = Sheet(onClose, "Server") {
    var typed by remember { mutableStateOf(current) }
    val address = Api.serverAddress(typed)
    val allowed = address == null || address.startsWith("https") || NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Words("Only change this if you run Strata yourself.", Type.small)
        Field(typed, { typed = it }, "Address", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), error = if (!allowed) "Strata only connects over https" else "That is not a web address".takeIf { address == null && typed.isNotBlank() })
        PrimaryButton("Use this server", {
            core.settings.server = address!!
            onChange(address)
            onClose()
        }, Modifier.fillMaxWidth(), enabled = address != null && allowed)
    }
}
