package com.sonodial.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The same drawings the web app uses, as vectors. */
object Icons {
    private fun icon(name: String, w: Float = 24f, h: Float = 24f, fill: Boolean = false, stroke: Float = 1.8f, vararg paths: String) =
        ImageVector.Builder(name, w.dp, h.dp, w, h).apply {
            for (p in paths) addPath(
                pathData = addPathNodes(p),
                fill = if (fill) SolidColor(Color.White) else null,
                stroke = if (stroke > 0) SolidColor(Color.White) else null,
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }.build()

    private const val HEART =
        "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"

    val home = icon("home", fill = true, stroke = 0f, paths = arrayOf("M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6H9v6H5a1 1 0 0 1-1-1z"))
    val search = icon("search", paths = arrayOf("M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0", "M16 16l4.5 4.5"))
    val library = icon("library", fill = true, stroke = 0f, paths = arrayOf(
        "M3.5 5a1 1 0 0 1 1-1h1.4a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-1.4a1 1 0 0 1-1-1z",
        "M9 5a1 1 0 0 1 1-1h1.4a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H10a1 1 0 0 1-1-1z",
        "M13.7 6.3a1 1 0 0 1 .7-1.2l1.3-.4a1 1 0 0 1 1.2.7l3.8 13.1a1 1 0 0 1-.7 1.2l-1.3.4a1 1 0 0 1-1.2-.7z"))
    val heart = icon("heart", paths = arrayOf(HEART))
    val heartFull = icon("heartFull", fill = true, paths = arrayOf(HEART))
    val note = icon("note", paths = arrayOf("M5 17a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0", "M14 15a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0", "M10 17V5l9-2v12"))
    val noteFull = icon("noteFull", w = 769f, h = 769f, fill = true, stroke = 0f, paths = arrayOf(NOTE_LEFT, NOTE_RIGHT, NOTE_BODY))
    val clock = icon("clock", paths = arrayOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 7v5l3.5 2"))
    val chevron = icon("chevron", stroke = 2f, paths = arrayOf("M9 4l8 8-8 8"))
    val back = icon("back", stroke = 2f, paths = arrayOf("M19 12H5M11 6l-6 6 6 6"))
    val close = icon("close", paths = arrayOf("M6 6l12 12M18 6L6 18"))
    val shuffle = icon("shuffle", paths = arrayOf("M3 7h3.5c5 0 6 10 11 10H21M18 14l3 3-3 3M3 17h3.5c1.6 0 2.8-.8 3.8-2M13.7 9c1-1.2 2.3-2 4-2H21M18 4l3 3-3 3"))
    val play = icon("play", fill = true, stroke = 2.6f, paths = arrayOf("M7 4v16l13-8z"))
    val pause = icon("pause", fill = true, stroke = 0f, paths = arrayOf("M6 3h2.6a1.4 1.4 0 0 1 1.4 1.4v15.2A1.4 1.4 0 0 1 8.6 21H6a1.4 1.4 0 0 1-1.4-1.4V4.4A1.4 1.4 0 0 1 6 3z", "M15.4 3H18a1.4 1.4 0 0 1 1.4 1.4v15.2A1.4 1.4 0 0 1 18 21h-2.6a1.4 1.4 0 0 1-1.4-1.4V4.4A1.4 1.4 0 0 1 15.4 3z"))
    val previous = icon("previous", w = 36f, fill = true, stroke = 3f, paths = arrayOf("M17 3.5v17L4.5 12z", "M32 3.5v17L19.5 12z"))
    val next = icon("next", w = 36f, fill = true, stroke = 3f, paths = arrayOf("M4 3.5v17L16.5 12z", "M19 3.5v17L31.5 12z"))
    val volumeLow = icon("volumeLow", fill = true, stroke = 0f, paths = arrayOf("M3 9.5v5h4l5 4v-13l-5 4H3z"))
    val volumeHigh = icon("volumeHigh", stroke = 1.8f, paths = arrayOf("M3 9.5v5h4l5 4v-13l-5 4H3z", "M15.2 8.6a4.8 4.8 0 0 1 0 6.8M17.6 6.2a8.2 8.2 0 0 1 0 11.6"))

    val dots = icon("dots", fill = true, stroke = 0f, paths = arrayOf("M10.2 5a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0", "M10.2 12a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0", "M10.2 19a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0"))
    val plus = icon("plus", paths = arrayOf("M12 5v14M5 12h14"))
    val plusCircle = icon("plusCircle", paths = arrayOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 8v8M8 12h8"))
    val check = icon("check", stroke = 2.2f, paths = arrayOf("M5 12.5l4.5 4.5L19 7.5"))
    val timer = icon("timer", stroke = 1.6f, paths = arrayOf("M4.5 13.5a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0", "M12 9.5v4l2.5 1.5M9.5 3h5M12 3v3"))
    val queue = icon("queue", stroke = 1.6f, paths = arrayOf("M7 9h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6a2 2 0 0 1 2 -2z", "M7.5 5.5h9M9.5 2.5h5"))
    val lyrics = icon("lyrics", stroke = 1.6f, paths = arrayOf("M3 17.9 7.8 6.4 12.6 17.9M5.2 13.6H10.4", "M11.45 7H21.2M13.45 12H21.2M15.45 17H21.2"))
    val handle = icon("handle", paths = arrayOf("M5 9h14M5 15h14"))
    val edit = icon("edit", paths = arrayOf("M4 20l1-4L16.5 4.5a2.1 2.1 0 0 1 3 3L8 19z", "M14.5 6.5l3 3"))
    val trash = icon("trash", paths = arrayOf("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6"))
    val share = icon("share", paths = arrayOf("M12 15V4M8 8l4-4 4 4M5 13v6h14v-6"))
    val info = icon("info", paths = arrayOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 11v5M12 7.8v.2"))
    val rules = icon("rules", paths = arrayOf("M4 7h9M17 7h3M4 17h3M11 17h9", "M13 7a2 2 0 1 0 4 0a2 2 0 1 0 -4 0", "M7 17a2 2 0 1 0 4 0a2 2 0 1 0 -4 0"))
    val playNext = icon("playNext", paths = arrayOf("M4 6h11M4 11h7M4 16h7M17 12v6M14 15h6"))
    val playlists = icon("playlists", paths = arrayOf("M4 6h10M4 11h7M4 16h5M18.5 15.5V5l3 1.5", "M13.5 16a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0"))
    val disc = icon("disc", paths = arrayOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0"))
    val person = icon("person", paths = arrayOf("M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M4.5 20c.8-4 3.8-6 7.5-6s6.7 2 7.5 6"))
    val grid = icon("grid", paths = arrayOf("M5 3.5h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z", "M15 3.5h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z", "M5 13.5h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z", "M15 13.5h4a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1 -1.5 1.5h-4a1.5 1.5 0 0 1 -1.5 -1.5v-4a1.5 1.5 0 0 1 1.5 -1.5z"))
    val stations = icon("stations", paths = arrayOf("M10.2 12a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0", "M8.3 15.8a5.300 5.300 0 0 1 0-7.600M15.700 8.200a5.300 5.300 0 0 1 0 7.600M5.400 18.700a9.400 9.400 0 0 1 0-13.400M18.600 5.300a9.400 9.400 0 0 1 0 13.400"))
    val download = icon("download", paths = arrayOf("M12 4v11M8 11.500l4 4 4-4M5 19.500h14"))
    val translate = icon("translate", paths = arrayOf("M4 5h9M8.5 3v2M6 5c.5 3 2.5 5.5 5.5 7M12 5c-.5 3-3 6-7 8", "M12 20l4-9 4 9M13.4 17.2h5.2"))
    val folder = icon("folder", paths = arrayOf("M3.5 7a2 2 0 0 1 2-2h3.700l2.300 2.500h7a2 2 0 0 1 2 2v7.500a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z"))
    val gear = icon("gear", paths = arrayOf("M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0", "M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1 0 2.83 2 2 0 0 1-2.83 0l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-2 2 2 2 0 0 1-2-2v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83 0 2 2 0 0 1 0-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1-2-2 2 2 0 0 1 2-2h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 0-2.83 2 2 0 0 1 2.83 0l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 2-2 2 2 0 0 1 2 2v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 0 2 2 0 0 1 0 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 2 2 2 2 0 0 1-2 2h-.09a1.65 1.65 0 0 0-1.51 1z"))

    private fun wave(name: String, d: String) = icon(name, w = 16f, h = 16f, stroke = 1.4f, paths = arrayOf(d))
    private val low = wave("low", "M1.00 2.50H1.88V2.50H2.75V2.50H3.62V2.50H4.50V13.50H5.38V13.50H6.25V13.50H7.12V13.50H8.00V2.50H8.88V2.50H9.75V2.50H10.62V2.50H11.50V13.50H12.38V13.50H13.25V13.50H14.12V13.50H15.00")
    private val standard = wave("standard", "M1.00 8.00H1.88V2.50H2.75V2.50H3.62V8.00H4.50V8.00H5.38V13.50H6.25V13.50H7.12V8.00H8.00V8.00H8.88V2.50H9.75V2.50H10.62V8.00H11.50V8.00H12.38V13.50H13.25V13.50H14.12V8.00H15.00")
    private val high = wave("high", "M1.00 6.17H1.70V2.50H2.40V2.50H3.10V2.50H3.80V6.17H4.50V9.83H5.20V13.50H5.90V13.50H6.60V13.50H7.30V9.83H8.00V6.17H8.70V2.50H9.40V2.50H10.10V2.50H10.80V6.17H11.50V9.83H12.20V13.50H12.90V13.50H13.60V13.50H14.30V9.83H15.00")
    private val hifi = wave("hifi", "M1.00 7.08H1.29V6.17H1.58V4.33H1.88V3.42H2.17V2.50H2.46V2.50H2.75V2.50H3.04V2.50H3.33V3.42H3.62V4.33H3.92V6.17H4.21V7.08H4.50V8.92H4.79V9.83H5.08V11.67H5.38V12.58H5.67V13.50H5.96V13.50H6.25V13.50H6.54V13.50H6.83V12.58H7.13V11.67H7.42V9.83H7.71V8.92H8.00V7.08H8.29V6.17H8.58V4.33H8.88V3.42H9.17V2.50H9.46V2.50H9.75V2.50H10.04V2.50H10.33V3.42H10.62V4.33H10.92V6.17H11.21V7.08H11.50V8.92H11.79V9.83H12.08V11.67H12.38V12.58H12.67V13.50H12.96V13.50H13.25V13.50H13.54V13.50H13.83V12.58H14.12V11.67H14.42V9.83H14.71V8.92H15.00")
    private val hires = wave("hires", "M1.00 8.00 L1.23 6.86 L1.47 5.76 L1.70 4.77 L1.93 3.91 L2.17 3.24 L2.40 2.77 L2.63 2.53 L2.87 2.53 L3.10 2.77 L3.33 3.24 L3.57 3.91 L3.80 4.77 L4.03 5.76 L4.27 6.86 L4.50 8.00 L4.73 9.14 L4.97 10.24 L5.20 11.23 L5.43 12.09 L5.67 12.76 L5.90 13.23 L6.13 13.47 L6.37 13.47 L6.60 13.23 L6.83 12.76 L7.07 12.09 L7.30 11.23 L7.53 10.24 L7.77 9.14 L8.00 8.00 L8.23 6.86 L8.47 5.76 L8.70 4.77 L8.93 3.91 L9.17 3.24 L9.40 2.77 L9.63 2.53 L9.87 2.53 L10.10 2.77 L10.33 3.24 L10.57 3.91 L10.80 4.77 L11.03 5.76 L11.27 6.86 L11.50 8.00 L11.73 9.14 L11.97 10.24 L12.20 11.23 L12.43 12.09 L12.67 12.76 L12.90 13.23 L13.13 13.47 L13.37 13.47 L13.60 13.23 L13.83 12.76 L14.07 12.09 L14.30 11.23 L14.53 10.24 L14.77 9.14 L15.00 8.00")

    fun of(q: Quality) = when (q) {
        Quality.LOW -> low
        Quality.STANDARD -> standard
        Quality.HIGH -> high
        Quality.HIFI -> hifi
        Quality.HIRES -> hires
    }
}

private const val NOTE_LEFT = "M232.0 641.4A115.9 70.4 -22 0 1 17.1 728.2A115.9 70.4 -22 0 1 232.0 641.4Z"
private const val NOTE_RIGHT = "M650.9 516.1A115.9 70.4 -22 0 1 436.0 602.9A115.9 70.4 -22 0 1 650.9 516.1Z"
private const val NOTE_BODY = "M190.1 143.6A26.8 26.8 0 0 1 209.9 117.7L620.3 6.9A26.8 26.8 0 0 1 654.1 32.8L654.1 532.9L609.0 532.9L609.0 165.3A26.8 26.8 0 0 0 575.2 139.4L255.0 225.8A26.8 26.8 0 0 0 235.2 251.7L235.2 658.2L190.1 658.2Z"

@Composable
fun Icon(image: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, label: String? = null) {
    Image(image, label, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

val NOTE = listOf(NOTE_LEFT, NOTE_RIGHT, NOTE_BODY)
