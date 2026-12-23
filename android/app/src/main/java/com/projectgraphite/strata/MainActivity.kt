package com.projectgraphite.strata

import android.content.Intent
import android.os.Bundle
import android.view.ViewTreeObserver
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.mutableStateOf
import androidx.activity.ComponentActivity
import com.projectgraphite.strata.ui.StrataUi
import com.projectgraphite.strata.ui.design.StrataTheme
import com.projectgraphite.strata.ui.passOn

class MainActivity : ComponentActivity() {
    private val arrived = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT).let { enableEdgeToEdge(it, it) }
        if (savedInstanceState == null && !passOn(intent)) arrived.value = intent
        setContent { StrataTheme { StrataUi(arrived) } }
        val content = findViewById<android.view.View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (core.session.value == Session.Opening) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!passOn(intent)) arrived.value = intent
    }

    override fun onStart() {
        super.onStart()
        if (core.settings.signedIn) core.sync.start()
    }

    override fun onStop() {
        core.sync.stop()
        super.onStop()
    }
}
