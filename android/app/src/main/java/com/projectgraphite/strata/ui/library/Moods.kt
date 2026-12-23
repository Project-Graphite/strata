package com.projectgraphite.strata.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.projectgraphite.strata.core
import com.projectgraphite.strata.model.Habit
import com.projectgraphite.strata.ui.design.Corner
import com.projectgraphite.strata.ui.design.Glyph
import com.projectgraphite.strata.ui.design.Gutter
import com.projectgraphite.strata.ui.design.Icons
import com.projectgraphite.strata.ui.design.Ring
import com.projectgraphite.strata.ui.design.Tone
import com.projectgraphite.strata.ui.design.Type
import com.projectgraphite.strata.ui.design.Words

val moods = listOf("Awful", "Bad", "Okay", "Good", "Great")

fun moodColor(mood: Int): Color = Tone.of(listOf("red", "orange", "yellow", "teal", "green")[mood - 1])

@Composable
fun MoodFace(mood: Int, size: Dp, color: Color) = Canvas(Modifier.size(size)) {
    val width = this.size.width
    val stroke = Stroke(width * .075f, cap = StrokeCap.Round)
    val bend = (mood - 3) * width * .085f
    drawCircle(color, width / 2 - stroke.width / 2, style = stroke)
    listOf(.35f, .65f).forEach { drawCircle(color, width * .055f, Offset(width * it, width * .4f)) }
    drawPath(
        Path().apply {
            moveTo(width * .32f, width * .65f - bend / 2)
            quadraticTo(width / 2, width * .65f + bend, width * .68f, width * .65f - bend / 2)
        },
        color,
        style = stroke,
    )
}

@Composable
fun MoodPicker(mood: Int?, onPick: (Int?) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        moods.forEachIndexed { index, label ->
            val value = index + 1
            val chosen = value == mood
            Column(
                Modifier
                    .weight(1f)
                    .clip(Corner.field)
                    .background(if (chosen) moodColor(value).copy(alpha = .16f) else Color.Transparent)
                    .clickable(role = Role.RadioButton) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onPick(if (chosen) null else value)
                    }
                    .semantics { selected = chosen }
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MoodFace(value, 28.dp, if (chosen) moodColor(value) else Tone.muted)
                Words(label, Type.tiny, color = if (chosen) Tone.ink else Tone.muted, lines = 1)
            }
        }
    }
}

@Composable
fun HabitStrip(habits: List<Habit>) {
    val haptics = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        habits.forEach { habit ->
            Row(
                Modifier
                    .clip(Corner.card)
                    .background(Tone.surface)
                    .clickable(role = Role.Checkbox) {
                        haptics.performHapticFeedback(if (habit.checkedToday) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                        core.act.check(habit, !habit.checkedToday)
                    }
                    .semantics {
                        contentDescription = "${habit.name}, ${habit.thisWeek} of ${habit.perWeek} this week"
                        toggleableState = if (habit.checkedToday) ToggleableState.On else ToggleableState.Off
                    }
                    .heightIn(min = 56.dp)
                    .padding(start = 10.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ring(habit.thisWeek.toFloat() / habit.perWeek, Tone.live, 34.dp, 3.dp) { if (habit.checkedToday) Glyph(Icons.check, size = 16.dp, tint = Tone.live) }
                Column(Modifier.widthIn(max = 150.dp)) {
                    Words(habit.name, Type.label, color = Tone.ink, lines = 1)
                    Words("${habit.thisWeek} of ${habit.perWeek}", Type.tiny, Modifier.padding(top = 2.dp), lines = 1)
                }
            }
        }
    }
}
