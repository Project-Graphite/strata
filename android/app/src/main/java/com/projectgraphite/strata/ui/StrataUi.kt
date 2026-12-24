package com.projectgraphite.strata.ui

import android.content.Intent
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.projectgraphite.strata.Session
import com.projectgraphite.strata.core
import com.projectgraphite.strata.core.Notice
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Empty
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.LocalReducedMotion
import com.projectgraphite.strata.ui.design.Settle
import com.projectgraphite.strata.ui.design.TextAction
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words
import com.projectgraphite.strata.ui.library.LibraryScreen
import com.projectgraphite.strata.ui.money.MoneyScreen
import com.projectgraphite.strata.ui.plan.PlanScreen
import com.projectgraphite.strata.ui.today.CaptureSheet
import com.projectgraphite.strata.ui.today.TodayScreen
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay

@Composable
fun StrataUi(arrived: MutableState<Intent?>) {
    val session by core.session.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Tone.paper)) {
        when (session) {
            Session.Opening -> Unit
            Session.SignedOut -> SignIn(arrived)
            Session.SignedIn -> Locked { Workspace(arrived) }
        }
        Notices(Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Workspace(arrived: MutableState<Intent?>) {
    val navigator = rememberSaveable(saver = Navigator.Saver) { Navigator() }.also { failures.navigator = it }
    val still = LocalReducedMotion.current
    val scenes = remember { SeekableTransitionState(navigator.place) }
    val transition = rememberTransition(scenes, "place")
    val kept = rememberSaveableStateHolder()

    LaunchedEffect(arrived.value) {
        arrived.value?.let { navigator.follow(it) }
        arrived.value = null
    }
    LaunchedEffect(navigator.place) {
        if (scenes.currentState != navigator.place) if (still) scenes.snapTo(navigator.place) else scenes.animateTo(navigator.place)
    }
    BackHandler(navigator.place.stack.isEmpty() && navigator.place.tab != Tab.Today) { navigator.show(Tab.Today) }
    PredictiveBackHandler(navigator.place.stack.isNotEmpty()) { progress ->
        try {
            progress.collect { scenes.seekTo(it.progress * .6f, navigator.behind) }
            navigator.back()
        } catch (cancelled: CancellationException) {
            scenes.snapTo(navigator.place)
            throw cancelled
        }
    }
    CompositionLocalProvider(LocalNavigator provides navigator) {
        transition.AnimatedContent(Modifier.fillMaxSize(), transitionSpec = { movement(initialState, targetState) }) { place ->
            Column(Modifier.fillMaxSize().background(Tone.paper)) {
                val route = place.stack.lastOrNull()
                val key = route?.let { "${place.stack.size}:$it" } ?: place.tab.name
                val reason = failures.reason(place)
                Box(Modifier.weight(1f)) {
                    if (reason == null) kept.SaveableStateProvider(key) { if (route == null) Root(place.tab) else Screen(route) }
                    else Failed(reason, route != null) {
                        kept.removeState(key)
                        failures.forget(place)
                    }
                }
                if (route == null) TabBar(place.tab)
            }
        }
        navigator.draft?.let { CaptureSheet(it) { navigator.draft = null } }
    }
}

private fun movement(from: Place, to: Place): ContentTransform {
    val deeper = to.stack.size > from.stack.size
    return when {
        to.stack.size == from.stack.size -> fadeIn(tween(140)) togetherWith fadeOut(tween(90))
        deeper -> (slideInHorizontally(tween(280, easing = Settle)) { it / 5 } + fadeIn(tween(180))) togetherWith (scaleOut(tween(280, easing = Settle), .97f) + fadeOut(tween(200)))
        else -> (scaleIn(tween(260, easing = Settle), .97f) + fadeIn(tween(180))) togetherWith (slideOutHorizontally(tween(260, easing = Settle)) { it / 3 } + fadeOut(tween(180)))
    }.apply { targetContentZIndex = to.stack.size.toFloat() }
}

@Composable
private fun Root(tab: Tab) = when (tab) {
    Tab.Today -> TodayScreen()
    Tab.Plan -> PlanScreen()
    Tab.Money -> MoneyScreen()
    Tab.Library -> LibraryScreen()
}

@Composable
private fun Failed(reason: String, opened: Boolean, onRetry: () -> Unit) = Column(Modifier.fillMaxSize()) {
    if (opened) Bar("") else Spacer(Modifier.statusBarsPadding())
    Empty(Icons.refresh, "This screen ran into a problem", "Only this screen failed. Everything else in Strata still works.", action = "Try again", onAction = onRetry)
    Words(reason, Type.tiny, Modifier.fillMaxWidth().padding(horizontal = 36.dp), lines = 4, align = TextAlign.Center)
}

@Composable
private fun TabBar(tab: Tab) {
    val navigator = LocalNavigator.current
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(Tone.paper)
            .drawBehind { drawLine(Tone.lineSoft, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .navigationBarsPadding()
            .height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable
        fun Item(item: Tab) = Column(
            Modifier.weight(1f).height(64.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { navigator.show(item) }.semantics { selected = item == tab },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Glyph(item.icon, tint = if (item == tab) Tone.ink else Tone.faint, size = 24.dp)
            Words(item.label, Type.tiny, Modifier.padding(top = 4.dp), color = if (item == tab) Tone.ink else Tone.muted)
        }
        Item(Tab.Today)
        Item(Tab.Plan)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(width = 54.dp, height = 44.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Tone.ink)
                    .clickable(role = Role.Button) {
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        navigator.capture()
                    },
                contentAlignment = Alignment.Center,
            ) { Glyph(Icons.plus, "Add something", tint = Tone.paper) }
        }
        Item(Tab.Money)
        Item(Tab.Library)
    }
}

@Composable
private fun Notices(modifier: Modifier) {
    var notice by remember { mutableStateOf<Notice?>(null) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        core.store.notices.collect {
            notice = it
            shown = true
        }
    }
    LaunchedEffect(notice) {
        delay(if (notice?.action == null) 3_000 else 5_000)
        shown = false
    }
    AnimatedVisibility(shown, modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 76.dp), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
        notice?.let { current ->
            Row(
                Modifier.clip(Corner.field).background(Tone.ink).heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Words(current.text, Type.small, Modifier.weight(1f, fill = false).padding(vertical = 12.dp), color = Tone.paper, lines = 4)
                current.action?.let {
                    TextAction(it, {
                        shown = false
                        current.onAction()
                    }, color = Tone.paper)
                }
            }
        }
    }
}
