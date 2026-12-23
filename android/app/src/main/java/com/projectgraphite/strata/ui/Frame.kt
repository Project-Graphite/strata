package com.projectgraphite.strata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.View
import com.projectgraphite.strata.model.Resources
import com.projectgraphite.strata.ui.design.Avatar
import com.projectgraphite.strata.ui.design.Dot
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Gap
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.IconAction
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.PrimaryButton
import com.projectgraphite.strata.ui.design.QuietButton
import com.projectgraphite.strata.ui.design.Skeleton
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import kotlinx.coroutines.launch

@Composable
fun RootHeader(title: String, subtitle: String? = null) {
    val navigator = LocalNavigator.current
    val unread = data(Resources.unread)?.unread ?: 0
    val online by core.sync.online.collectAsStateWithLifecycle()
    val waiting by core.store.pending.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = Gutter + 4.dp, end = 10.dp, top = 6.dp, bottom = 8.dp).heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(title, Type.title, Modifier.semantics { heading() }, lines = 1)
            if (!online || waiting > 0) {
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!online) Glyph(Icons.offline, size = 14.dp, tint = Tone.warn)
                    Words(listOfNotNull("Offline".takeIf { !online }, if (waiting > 0) "$waiting change${if (waiting == 1) "" else "s"} to send" else null).joinToString(" · "), Type.small, color = Tone.warn, lines = 1)
                }
            } else if (subtitle != null) {
                Words(subtitle, Type.small, Modifier.padding(top = 2.dp), lines = 1)
            }
        }
        IconAction(Icons.search, "Search", { navigator.open(Route.Search) })
        Box {
            IconAction(Icons.bell, if (unread > 0) "Inbox, $unread unread" else "Inbox", { navigator.open(Route.Inbox) })
            if (unread > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = (-9).dp, y = 9.dp)) { Dot(Tone.danger, 9.dp) }
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Settings") { navigator.open(Route.Settings) }, contentAlignment = Alignment.Center) { Avatar(profile()?.displayName.orEmpty(), 30.dp) }
    }
}

@Composable
fun Bar(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    val navigator = LocalNavigator.current
    Row(Modifier.fillMaxWidth().background(Tone.paper).statusBarsPadding().height(56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.back, "Back", { navigator.back() })
        if (title.isEmpty()) Spacer(Modifier.weight(1f)) else Words(title, Type.heading, Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() }, lines = 1)
        actions()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Scrolling(modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), root: Boolean = false, content: LazyListScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    PullToRefreshBox(
        refreshing,
        {
            scope.launch {
                refreshing = true
                core.store.refreshWatched()
                refreshing = false
            }
        },
        modifier.fillMaxSize(),
    ) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 28.dp + if (root) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            item("top") { Gap(1.dp) }
            content()
        }
    }
}

@Composable
fun Detail(title: String, actions: @Composable RowScope.() -> Unit = {}, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) = Column(Modifier.fillMaxSize()) {
    Bar(title, actions)
    Scrolling(Modifier.weight(1f), state, content = content)
}

@Composable
fun SaveBar(changed: Boolean, valid: Boolean, onDiscard: () -> Unit, onSave: () -> Unit) {
    val leave by rememberUpdatedState(onSave)
    DisposableEffect(Unit) { onDispose { leave() } }
    if (changed) Row(Modifier.navigationBarsPadding().padding(horizontal = Gutter, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuietButton("Discard", onDiscard, Modifier.weight(1f))
        PrimaryButton("Save", onSave, Modifier.weight(1f), enabled = valid)
    }
}

fun <T> LazyListScope.loaded(view: View<T>, rows: Int = 6, content: LazyListScope.(T) -> Unit) {
    val data = view.data
    when {
        data != null -> content(data)
        view.error != null -> item { Empty(Icons.offline, "Nothing to show yet", view.error) }
        view.loading -> item { Skeleton(rows) }
    }
}
