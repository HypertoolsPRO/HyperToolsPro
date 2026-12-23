package io.github.hypertoolspro.compose.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Bottom-bar glyph: the island silhouette from the app's launcher artwork. */
internal val SuperIslandNavIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SuperIsland",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(5f, 12f)
            horizontalLineTo(19f)
            arcToRelative(2.5f, 2.5f, 0f, false, true, 0f, 5f)
            horizontalLineTo(5f)
            arcToRelative(2.5f, 2.5f, 0f, false, true, 0f, -5f)
            close()
            moveTo(7.5f, 12f)
            arcToRelative(4.5f, 4.5f, 0f, true, true, 9f, 0f)
            arcToRelative(4.5f, 4.5f, 0f, true, true, -9f, 0f)
            close()
        }
    }.build()
}
