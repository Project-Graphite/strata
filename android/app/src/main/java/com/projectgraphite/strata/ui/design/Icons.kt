package com.projectgraphite.strata.ui.design

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun icon(path: String): Lazy<ImageVector> = lazy {
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 1.75f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .build()
}

object Icons {
    val today by icon("M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM12 2v1.5M12 20.5V22M4.9 4.9 6 6M18 18l1.1 1.1M2 12h1.5M20.5 12H22M4.9 19.1 6 18M18 6l1.1-1.1")
    val plan by icon("M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 10h16M8.5 3v4M15.5 3v4M8.5 14.5l2 2 4.5-4")
    val wallet by icon("M4 8a2 2 0 0 1 2-2h11a2 2 0 0 1 2 2v1M4 8v9a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-6a2 2 0 0 0-2-2H6a2 2 0 0 1-2-2zM16 14h.01")
    val library by icon("M5 4h4v16H5zM9 4h4v16H9zM14.2 5.4l3.8-1 3.6 14.2-3.8 1z")
    val plus by icon("M12 5v14M5 12h14")
    val search by icon("M11 5a6 6 0 1 0 0 12 6 6 0 0 0 0-12zM15.5 15.5 20 20")
    val bell by icon("M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 20.5a2 2 0 0 0 4 0")
    val check by icon("M5 12.5l4.5 4.5L19 7")
    val close by icon("M6 6l12 12M18 6 6 18")
    val back by icon("M19 12H5M11 6l-6 6 6 6")
    val chevron by icon("M9 6l6 6-6 6")
    val before by icon("M15 6l-6 6 6 6")
    val down by icon("M6 9l6 6 6-6")
    val more by icon("M5 12h.01M12 12h.01M19 12h.01")
    val calendar by icon("M6 5h12a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM4 10h16M8.5 3v4M15.5 3v4")
    val clock by icon("M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 8v4.5l3 1.8")
    val repeat by icon("M5 11V9a3 3 0 0 1 3-3h10M15 3l3 3-3 3M19 13v2a3 3 0 0 1-3 3H6M9 21l-3-3 3-3")
    val flag by icon("M6 21V4M6 5c4-2 7 2 12 0v8c-5 2-8-2-12 0")
    val page by icon("M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM14 3v5h5M9 13h6M9 17h4")
    val note by icon("M5 4h14a1 1 0 0 1 1 1v9l-6 6H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM14 20v-5a1 1 0 0 1 1-1h5M8 9h8M8 13h3")
    val board by icon("M4 5h16a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM12 16v2M8 21l4-3 4 3")
    val bookmark by icon("M7 4h10a1 1 0 0 1 1 1v15l-6-4-6 4V5a1 1 0 0 1 1-1z")
    val folder by icon("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val file by icon("M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM14 3v5h5")
    val journal by icon("M4 20l1-4L16.5 4.5a2.1 2.1 0 0 1 3 3L8 19zM14.5 6.5l3 3")
    val target by icon("M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 12h.01")
    val habit by icon("M5 12a7 7 0 0 1 12-5l2 2M19 4v5h-5M19 12a7 7 0 0 1-12 5l-2-2M5 20v-5h5")
    val people by icon("M9 5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zM3 20c0-3.5 2.5-5.5 6-5.5s6 2 6 5.5M16 5.5a3.2 3.2 0 0 1 0 6M17.5 14.8c2.2.6 3.5 2.4 3.5 5.2")
    val person by icon("M12 4a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM5 20c0-4 3-6 7-6s7 2 7 6")
    val recipe by icon("M7 3v7M4.5 3v4.5a2.5 2.5 0 0 0 5 0V3M7 10v11M17 21v-7h-3c0-6 1-10 3-11z")
    val spaces by icon("M12 3l8.5 4.7L12 12.4 3.5 7.7zM3.5 12 12 16.7 20.5 12M3.5 16.2 12 20.9l8.5-4.7")
    val settings by icon("M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4")
    val trash by icon("M5 7h14M10 4h4M7 7l1 13h8l1-13M10.5 11v5M13.5 11v5")
    val pin by icon("M9 4h6l-1 6 3 3H7l3-3zM12 13v7")
    val link by icon("M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1-1")
    val open by icon("M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5")
    val up by icon("M12 19V5M6 11l6-6 6 6")
    val downward by icon("M12 5v14M6 13l6 6 6-6")
    val swap by icon("M4 8h14M14 4l4 4-4 4M20 16H6M10 12l-4 4 4 4")
    val phone by icon("M8 3h8a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM11 18h2")
    val lock by icon("M6 11h12a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1zM8 11V8a4 4 0 0 1 8 0v3")
    val signOut by icon("M14 4h4a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-4M10 8l-4 4 4 4M6 12h9")
    val download by icon("M12 4v11M7 11l5 5 5-5M5 20h14")
    val refresh by icon("M5 12a7 7 0 0 1 12-5l2 2M19 4v5h-5M19 12a7 7 0 0 1-12 5l-2-2M5 20v-5h5")
    val offline by icon("M4 4l16 16M9 9.5a6 6 0 0 0-4 2M13 9a7 7 0 0 1 6 2.5M8.5 15a5 5 0 0 1 5.5-1M12 19h.01")
    val chart by icon("M5 20V10M10 20V4M15 20v-7M20 20V8")
    val card by icon("M4 6h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1zM3 10h18M7 15h3")
    val gift by icon("M4 9h16v4H4zM6 13v7h12v-7M12 9v11M12 9c-4 0-5-5-2-5 2 0 2 5 2 5zM12 9c4 0 5-5 2-5-2 0-2 5-2 5z")
    val location by icon("M12 21s7-6.2 7-11a7 7 0 0 0-14 0c0 4.8 7 11 7 11zM12 7.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z")
    val heart by icon("M12 20S4 15.5 4 9.8A4.3 4.3 0 0 1 12 7.6 4.3 4.3 0 0 1 20 9.8C20 15.5 12 20 12 20z")
    val home by icon("M4 11l8-7 8 7M6 9.5V20h12V9.5M10 20v-5h4v5")
    val power by icon("M13 3 5 14h6l-1 7 8-11h-6z")
    val ticket by icon("M4 7h16v3.5a1.5 1.5 0 0 0 0 3V17H4v-3.5a1.5 1.5 0 0 0 0-3zM14 7v10")
    val cart by icon("M3 4h2.5l2 11h10l2-8H6.3M9 19.5h.01M16 19.5h.01")
    val luggage by icon("M5 8h14a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1zM9 8V5h6v3")
    val video by icon("M4 7h11a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1zM16 10.5l5-3v9l-5-3z")
    val message by icon("M5 5h14a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1h-8l-5 4v-4H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z")
    val list by icon("M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01")
    val bold by icon("M7 5h6a3.5 3.5 0 0 1 0 7H7zM7 12h7a3.5 3.5 0 0 1 0 7H7z")
    val italic by icon("M10 5h7M7 19h7M14 5l-4 14")
    val strike by icon("M4 12h16M16.5 7.5C16 5.8 14.3 5 12 5c-2.6 0-4.5 1.2-4.5 3.2 0 .9.4 1.6 1.2 2.2M7.5 16c.4 1.9 2 3 4.5 3 2.7 0 4.5-1.3 4.5-3.3 0-.5-.1-1-.3-1.4")
    val code by icon("M8.5 7 3.5 12l5 5M15.5 7l5 5-5 5")
    val indent by icon("M4 6h16M4 18h16M11 12h9M4 9.5 6.5 12 4 14.5")
    val outdent by icon("M4 6h16M4 18h16M11 12h9M6.5 9.5 4 12l2.5 2.5")
    val quote by icon("M9.5 7C6.5 8 5 10.5 5 14v3h5v-5H7.3M18.5 7c-3 1-4.5 3.5-4.5 7v3h5v-5h-2.7")
    val heading by icon("M6 5v14M18 5v14M6 12h12")
    val text by icon("M5 6h14M12 6v13M9.5 19h5")
    val checklist by icon("M4 6.5 5.5 8 8.5 5M4 16.5 5.5 18l3-3M12 6.5h8M12 16.5h8")
    val numbers by icon("M10 6h10M10 12h10M10 18h10M4.5 5l1.2-.6V8.5M4 14.8c.3-.9 2.2-1 2.2.2 0 .9-2.2 1.4-2.2 2.7h2.4")
    val redo by icon("M16 5l4 4-4 4M20 9H10a6 6 0 0 0 0 12h3")
    val image by icon("M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM4 16l4.5-4.5 4 4 2.5-2.5 5 5M15 9.5h.01")
    val table by icon("M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM4 10h16M4 14.5h16M12 5v14")
    val undo by icon("M8 5 4 9l4 4M4 9h10a6 6 0 0 1 0 12h-3")
    val sparkle by icon("M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM18.5 15.5l.7 1.8 1.8.7-1.8.7-.7 1.8-.7-1.8-1.8-.7 1.8-.7z")
}

@Composable
fun Glyph(icon: ImageVector, description: String? = null, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 22.dp) =
    Icon(icon, description, modifier.size(size), tint)
