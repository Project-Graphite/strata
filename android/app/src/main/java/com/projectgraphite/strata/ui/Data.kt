package com.projectgraphite.strata.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Resource
import com.projectgraphite.strata.core.View
import com.projectgraphite.strata.model.Me
import com.projectgraphite.strata.model.Resources

@Composable
fun <T> watch(resource: Resource<T>): State<View<T>> {
    DisposableEffect(resource.path) {
        val watching = core.store.watch(resource)
        onDispose(watching::close)
    }
    return remember(resource.path) { core.store.view(resource) }.collectAsStateWithLifecycle()
}

@Composable
fun <T> data(resource: Resource<T>): T? {
    val view by watch(resource)
    return view.data
}

@Composable
fun profile(): Me? = data(Resources.me)

@Composable
fun homeCurrency(): String = profile()?.homeCurrency ?: data(Resources.month())?.currency ?: "USD"
