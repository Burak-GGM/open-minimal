package org.openminimal.launcher.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.openminimal.launcher.data.IconCurve
import org.openminimal.launcher.data.IconOutline
import org.openminimal.launcher.data.ResolvedIconShape

internal fun ResolvedIconShape.composeShape(): Shape = composeIconShapes.getValue(this)

private val composeIconShapes = ResolvedIconShape.entries.associateWith { shape ->
    when (shape) {
        ResolvedIconShape.SQUIRCLE, ResolvedIconShape.TEARDROP -> IconMaskShape(shape)
        else -> RoundedCornerShape(percent = (shape.cornerFraction * 100).toInt())
    }
}

private data class IconMaskShape(val shape: ResolvedIconShape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(iconPath(IconOutline.forShape(shape), size.width, size.height))
}

internal fun iconPath(
    curves: List<IconCurve>,
    width: Float,
    height: Float,
    left: Float = 0f,
    top: Float = 0f,
): Path = Path().apply {
    moveTo(left + width / 2f, top)
    for (curve in curves) {
        cubicTo(
            left + curve.control1X * width, top + curve.control1Y * height,
            left + curve.control2X * width, top + curve.control2Y * height,
            left + curve.endX * width, top + curve.endY * height,
        )
    }
    close()
}
