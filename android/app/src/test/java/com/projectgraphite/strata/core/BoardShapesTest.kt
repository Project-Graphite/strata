package com.projectgraphite.strata.core

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardShapesTest {
    private fun element(text: String): JsonObject = json.parseToJsonElement(text).jsonObject

    private fun assertNear(expected: Rect, actual: Rect) = listOf(expected.left to actual.left, expected.top to actual.top, expected.right to actual.right, expected.bottom to actual.bottom).forEach { (one, other) -> assertEquals(one, other, .01f) }

    @Test
    fun `deleted shapes are left out and the rest keep their order`() {
        val shapes = readShapes(
            listOf(
                element("""{"id":"b","type":"ellipse","x":0,"y":0,"width":10,"height":10,"index":"a2"}"""),
                element("""{"id":"gone","type":"ellipse","x":900,"y":0,"width":10,"height":10,"index":"a0","isDeleted":true}"""),
                element("""{"id":"a","type":"rectangle","x":5,"y":5,"width":10,"height":10,"index":"a1","backgroundColor":"transparent"}"""),
            ),
        )
        assertEquals(listOf("a", "b"), shapes.map(BoardShape::id))
        assertNull(shapes.first().fill)
        assertNear(Rect(0f, 0f, 15f, 15f), shapes.bounds()!!)
    }

    @Test
    fun `an arrow drawn up and to the left is measured by its points`() {
        val arrow = readShapes(listOf(element("""{"id":"a","type":"arrow","x":100,"y":100,"width":60,"height":40,"points":[[0,0],[-60,-40]]}""")))
        assertNear(Rect(40f, 60f, 100f, 100f), arrow.bounds()!!)
    }

    @Test
    fun `a turned shape takes the room it really covers`() {
        val turned = readShapes(listOf(element("""{"id":"a","type":"rectangle","x":0,"y":0,"width":100,"height":20,"angle":${PI / 2}}""")))
        assertNear(Rect(40f, -40f, 60f, 60f), turned.bounds()!!)
    }

    @Test
    fun `an empty board has no bounds`() = assertNull(readShapes(emptyList()).bounds())

    @Test
    fun `fitting centres the drawing and never blows a small one up`() {
        val screen = Size(400f, 800f)
        val wide = Rect(0f, 0f, 1_000f, 100f).fitted(screen, 20f, 2f)
        assertEquals(.36f, wide.scale, .001f)
        assertEquals(Offset(200f, 400f), Offset(500f, 50f) * wide.scale + wide.offset)
        assertEquals(2f, Rect(0f, 0f, 4f, 4f).fitted(screen, 20f, 2f).scale, 0f)
    }

    @Test
    fun `zooming keeps the point under the fingers still`() {
        val view = BoardView(1f, Offset(10f, 20f))
        val fingers = Offset(110f, 220f)
        val board = (fingers - view.offset) / view.scale
        val zoomed = view.zoomed(2f, fingers, Offset.Zero)
        assertEquals(fingers, board * zoomed.scale + zoomed.offset)
        assertEquals(12f, view.zoomed(1_000f, fingers, Offset.Zero).scale, 0f)
    }

    @Test
    fun `shapes off the screen are skipped`() {
        val view = BoardView(2f, Offset(-200f, 0f))
        assertTrue(view.shows(Rect(100f, 0f, 120f, 20f), Size(400f, 400f)))
        assertFalse(view.shows(Rect(0f, 0f, 20f, 20f), Size(400f, 400f)))
    }

    @Test
    fun `black ink turns light on the dark board and white paper turns dark`() {
        assertTrue(darkened(.12f, .12f, .12f).toList().all { it > .7f })
        assertTrue(darkened(1f, 1f, 1f).toList().all { it < .1f })
    }
}
