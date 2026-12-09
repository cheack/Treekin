package app.familygem.geni.profile

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The line icons of the Profile design (24 x 24, 2 px round strokes), drawn from their SVG path data. */
internal object ProfileIcons {

    private fun stroke(name: String, vararg paths: String, width: Float = 2f) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        for (d in paths) addPath(PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()

    private fun fill(name: String, vararg paths: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        for (d in paths) addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
    }.build()

    val back by lazy { stroke("back", "M15 18l-6-6 6-6") }
    val more by lazy { fill("more", "M12 3a2 2 0 1 0 0 4 2 2 0 0 0 0-4z", "M12 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4z", "M12 17a2 2 0 1 0 0 4 2 2 0 0 0 0-4z") }
    val edit by lazy { stroke("edit", "M12 20h9", "M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z") }
    val plus by lazy { stroke("plus", "M12 5v14M5 12h14") }
    val check by lazy { stroke("check", "M20 6 9 17l-5-5", width = 2.4f) }
    val lock by lazy { stroke("lock", "M6 11h12a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z", "M8 11V7a4 4 0 0 1 8 0v4") }
    val external by lazy { stroke("external", "M7 17 17 7M8 7h9v9") }
    /** Two branches from the bottom joining into one line that goes up: two profiles become one. */
    val merge by lazy { stroke("merge", "M8 7l4-4 4 4", "M12 3v7", "M12 10c0 4.5-7 5-7 11", "M12 10c0 4.5 7 5 7 11") }
    val download by lazy { stroke("download", "M12 3v12M7 10l5 5 5-5M5 21h14") }
    val trash by lazy { stroke("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3") }
    val diagram by lazy { stroke("diagram", "M12 3v6M12 9H6v4M12 9h6v4M4 13h4v4H4zM16 13h4v4h-4z") }
    val family by lazy { stroke("family", "M15 8a3 3 0 1 0-6 0 3 3 0 0 0 6 0z", "M5 20a7 7 0 0 1 14 0") }
    val photo by lazy { stroke("photo", "M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z", "M4 16l5-5 4 4 3-3 4 4") }
    val document by lazy { stroke("document", "M14 3H6a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8z", "M14 3v5h5M9 13h6M9 17h6") }
    val list by lazy { stroke("list", "M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01", width = 2f) }
    val video by lazy { stroke("video", "M4 6h11a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z", "M16 10l5-3v10l-5-3") }
}
