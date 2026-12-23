package com.projectgraphite.strata.core

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var server: String
        get() = prefs.getString("server", DEFAULT_SERVER)!!
        set(value) = prefs.edit { putString("server", value) }

    var signedIn: Boolean
        get() = prefs.getBoolean("signed_in", false)
        set(value) = prefs.edit { putBoolean("signed_in", value) }

    private val lock = mutableStateOf(prefs.getBoolean("locked", false))
    var locked: Boolean
        get() = lock.value
        set(value) {
            lock.value = value
            prefs.edit { putBoolean("locked", value) }
        }

    var updatesItself: Boolean
        get() = prefs.getBoolean("updates_itself", true)
        set(value) = prefs.edit { putBoolean("updates_itself", value) }

    var lastVersion: String?
        get() = prefs.getString("last_version", null)
        set(value) = prefs.edit { putString("last_version", value) }

    fun text(key: String): String? = prefs.getString(key, null)

    fun keep(key: String, value: String?) = prefs.edit { putString(key, value) }
}
