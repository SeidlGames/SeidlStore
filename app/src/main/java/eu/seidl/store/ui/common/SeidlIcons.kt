package eu.seidl.store.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The few line icons the store needs (24 dp grid, 2 dp round strokes), drawn here instead of
 * pulling in the large material-icons-extended library, as in the other Seidl apps. Icon() tints them.
 */
object SeidlIcons {
    val Back = line("Back", "M19.5 12H5M11 5.5L4.5 12L11 18.5")
    val Refresh = line("Refresh", "M20 12a8 8 0 1 1-2.34-5.66M20.5 3.5v4.5H16")
    val Check = line("Check", "M5 12.5L10 17.5L19 7")
    val Download = line("Download", "M12 4v11M7.5 10.5L12 15l4.5-4.5M5 19.5h14")
    /** Open the app: an arrow out of a box. */
    val Open = line("Open", "M14 4.5h5.5V10M19.5 4.5L11 13M9 5.5H6.5a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V15")
    val More = filled(
        "More",
        "M12 4.5a1.75 1.75 0 1 1 0 3.5a1.75 1.75 0 1 1 0-3.5M12 10.25a1.75 1.75 0 1 1 0 3.5" +
            "a1.75 1.75 0 1 1 0-3.5M12 16a1.75 1.75 0 1 1 0 3.5a1.75 1.75 0 1 1 0-3.5",
    )

    private fun line(name: String, path: String, width: Float = 2f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()

    private fun filled(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
            .build()
}
