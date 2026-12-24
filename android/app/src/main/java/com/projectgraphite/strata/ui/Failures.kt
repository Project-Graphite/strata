package com.projectgraphite.strata.ui

import androidx.compose.runtime.mutableStateMapOf

class Failures {
    private val reasons = mutableStateMapOf<Place, String>()
    var navigator: Navigator? = null

    fun reason(place: Place): String? = reasons[place]

    fun isolate(error: Throwable): Boolean {
        val navigator = navigator ?: return false
        if (navigator.draft == null && navigator.place in reasons) return false
        reasons[navigator.place] = error.message ?: error.javaClass.simpleName
        return true
    }

    fun forget(place: Place) {
        reasons.remove(place)
    }
}

val failures = Failures()
