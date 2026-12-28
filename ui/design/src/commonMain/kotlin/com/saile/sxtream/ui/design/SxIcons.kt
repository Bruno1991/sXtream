package com.saile.sxtream.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Ícones próprios do sXtream (grade de 24, traço de 1,8), sem depender de biblioteca de ícones. */
object SxIcons {
    val Home: ImageVector by lazy { outline("Home", "M4 11 L12 4 L20 11 V20 H14.5 V14 H9.5 V20 H4 Z") }
    val Live: ImageVector by lazy { outline("Live", "M4 8 H20 V19 H4 Z M8 3.5 L12 8 L16 3.5") }
    val Movies: ImageVector by lazy { outline("Movies", "M4 9 H20 V20 H4 Z M4 9 L6 4.5 H18 L20 9 M9 4.5 L10.5 9 M14 4.5 L15.5 9") }
    val Series: ImageVector by lazy { outline("Series", "M4 9 H20 V20 H4 Z M6.5 6 H17.5 M9 3 H15") }
    val Person: ImageVector by lazy { outline("Person", "M12 4 A4 4 0 1 1 12 12 A4 4 0 1 1 12 4 Z M4.5 20.5 C5 16.5 8 15 12 15 C16 15 19 16.5 19.5 20.5") }
    val Search: ImageVector by lazy { outline("Search", "M10.5 4 A6.5 6.5 0 1 1 10.5 17 A6.5 6.5 0 1 1 10.5 4 Z M15.5 15.5 L20.5 20.5") }
    val Back: ImageVector by lazy { outline("Back", "M15 5 L8 12 L15 19") }
    val Forward: ImageVector by lazy { outline("Forward", "M9 5 L16 12 L9 19") }
    val Star: ImageVector by lazy { outline("Star", "M12 3.5 L14.6 9 L20.5 9.7 L16.1 13.8 L17.3 19.8 L12 16.8 L6.7 19.8 L7.9 13.8 L3.5 9.7 L9.4 9 Z") }
    val Check: ImageVector by lazy { outline("Check", "M5 12.5 L10 17.5 L19.5 7") }
    val Plus: ImageVector by lazy { outline("Plus", "M12 5 V19 M5 12 H19") }
    val Close: ImageVector by lazy { outline("Close", "M6 6 L18 18 M18 6 L6 18") }
    val Grid: ImageVector by lazy { outline("Grid", "M4 4 H10 V10 H4 Z M14 4 H20 V10 H14 Z M4 14 H10 V20 H4 Z M14 14 H20 V20 H14 Z") }
    val More: ImageVector by lazy { outline("More", "M12 5 V5.01 M12 12 V12.01 M12 19 V19.01") }
    val Rows: ImageVector by lazy { outline("Rows", "M4 6 H20 M4 12 H20 M4 18 H20") }
    val Lock: ImageVector by lazy { outline("Lock", "M6 11 H18 V20 H6 Z M8.5 11 V8 A3.5 3.5 0 0 1 15.5 8 V11") }
    val StarFilled: ImageVector by lazy { solid("StarFilled", "M12 3.5 L14.6 9 L20.5 9.7 L16.1 13.8 L17.3 19.8 L12 16.8 L6.7 19.8 L7.9 13.8 L3.5 9.7 L9.4 9 Z") }
    val Play: ImageVector by lazy { solid("Play", "M8 5 L19 12 L8 19 Z") }
    val Pause: ImageVector by lazy { solid("Pause", "M7 5 H10.5 V19 H7 Z M13.5 5 H17 V19 H13.5 Z") }
    val Next: ImageVector by lazy { solid("Next", "M6 5 L15 12 L6 19 Z M17 5 H19 V19 H17 Z") }

    private fun outline(name: String, path: String): ImageVector = builder(name).addPath(
        pathData = addPathNodes(path),
        stroke = SolidColor(Color.White),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

    private fun solid(name: String, path: String): ImageVector =
        builder(name).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.White)).build()

    private fun builder(name: String) = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
}
