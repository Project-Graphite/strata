package com.projectgraphite.strata.core

import android.net.ConnectivityManager
import android.net.Network
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

@Serializable
private class ChangeEvent(val topic: String? = null, val itemId: String? = null, val version: Long? = null, val state: Map<String, Long>? = null)

@Serializable
private class ChangeState(val state: Map<String, Long>? = null)

class Sync(private val api: Api, private val store: Store, private val scope: CoroutineScope, connectivity: ConnectivityManager, private val prefetched: () -> List<Resource<*>>) {
    private val reachable = MutableStateFlow(connectivity.activeNetwork != null)
    private var following: Job? = null

    val online: StateFlow<Boolean> = reachable.asStateFlow()

    init {
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                reachable.value = true
            }

            override fun onLost(network: Network) {
                reachable.value = false
            }
        })
    }

    fun start() {
        if (following?.isActive != true) following = scope.launch { follow() }
    }

    fun stop() {
        following?.cancel()
    }

    suspend fun once() {
        if (!store.flush()) return
        store.reconcile(api.send("GET", "/me/changes/state").read(ChangeState.serializer()).state)
        prefetched().forEach { store.refresh(it, force = false) }
    }

    private suspend fun follow() {
        var failures = 0
        while (true) {
            reachable.first { it }
            try {
                store.flush()
                var greeted = false
                api.events("/me/changes").collect { message ->
                    val event = json.decodeFromString(ChangeEvent.serializer(), message)
                    failures = 0
                    if (event.topic != null) {
                        store.nudge(event.topic, event.itemId, event.version)
                    } else if (!greeted) {
                        greeted = true
                        store.reconcile(event.state)
                        scope.launch { prefetched().forEach { store.refresh(it, force = false) } }
                    }
                }
            } catch (_: IOException) {
                failures++
            } catch (_: SerializationException) {
                failures++
            } catch (error: ApiException) {
                if (error.status == 401) return
                failures++
            }
            withTimeoutOrNull(if (failures == 0) 200L else minOf(1_000L shl minOf(failures, 5), 30_000L)) { reachable.first { !it } }
        }
    }
}
