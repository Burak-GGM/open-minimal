package org.openminimal.launcher.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Lightweight 24dp vector icons used for top-level settings categories. */
internal object SettingsIcons {
    private val strokeColor = SolidColor(Color.Black)

    val Dock: ImageVector by lazy {
        vector("SettingsDock") {
            strokedPath {
                roundedRect(3f, 13.5f, 21f, 20f, 3f)
                moveTo(7.5f, 16.75f)
                lineTo(7.55f, 16.75f)
                moveTo(12f, 16.75f)
                lineTo(12.05f, 16.75f)
                moveTo(16.5f, 16.75f)
                lineTo(16.55f, 16.75f)
                moveTo(5f, 6.5f)
                lineTo(19f, 6.5f)
                moveTo(7f, 10f)
                lineTo(17f, 10f)
            }
        }
    }

    val IconsShape: ImageVector by lazy {
        vector("SettingsIconsShape") {
            strokedPath {
                circle(8f, 8f, 4f)
                roundedRect(13f, 4f, 20f, 11f, 2f)
                roundedRect(4f, 13f, 11f, 20f, 1f)
                moveTo(16.5f, 13f)
                lineTo(20.5f, 20f)
                lineTo(12.5f, 20f)
                close()
            }
        }
    }

    val Gestures: ImageVector by lazy {
        vector("SettingsGestures") {
            strokedPath {
                moveTo(12f, 19.5f)
                lineTo(12f, 5f)
                moveTo(7.5f, 9.5f)
                lineTo(12f, 5f)
                lineTo(16.5f, 9.5f)
                moveTo(7.5f, 15.5f)
                lineTo(12f, 20f)
                lineTo(16.5f, 15.5f)
            }
        }
    }

    val Presets: ImageVector by lazy {
        vector("SettingsPresets") {
            strokedPath {
                roundedRect(4f, 4f, 20f, 20f, 3f)
                moveTo(4f, 10f)
                lineTo(20f, 10f)
                moveTo(10f, 10f)
                lineTo(10f, 20f)
                circle(7.2f, 7f, 1f)
            }
        }
    }

    val Backup: ImageVector by lazy {
        vector("SettingsBackup") {
            strokedPath {
                roundedRect(3f, 4f, 21f, 9f, 1f)
                moveTo(5f, 9f)
                lineTo(5f, 19f)
                quadTo(5f, 20f, 6f, 20f)
                lineTo(18f, 20f)
                quadTo(19f, 20f, 19f, 19f)
                lineTo(19f, 9f)
                moveTo(10f, 13f)
                lineTo(14f, 13f)
            }
        }
    }

    val Widgets: ImageVector by lazy {
        vector("SettingsWidgets") {
            strokedPath {
                roundedRect(4f, 4f, 20f, 11f, 2f)
                roundedRect(4f, 14f, 10.5f, 20f, 1.5f)
                roundedRect(13.5f, 14f, 20f, 20f, 1.5f)
            }
        }
    }

    private fun vector(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private fun ImageVector.Builder.strokedPath(block: PathBuilder.() -> Unit) {
        path(
            stroke = strokeColor,
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx - r, cy)
        arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + r, cy)
        close()
    }

    private fun PathBuilder.roundedRect(left: Float, top: Float, right: Float, bottom: Float, r: Float) {
        moveTo(left + r, top)
        lineTo(right - r, top)
        quadTo(right, top, right, top + r)
        lineTo(right, bottom - r)
        quadTo(right, bottom, right - r, bottom)
        lineTo(left + r, bottom)
        quadTo(left, bottom, left, bottom - r)
        lineTo(left, top + r)
        quadTo(left, top, left + r, top)
        close()
    }
}
