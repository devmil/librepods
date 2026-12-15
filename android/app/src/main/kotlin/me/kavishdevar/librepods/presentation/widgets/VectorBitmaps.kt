/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.LruCache
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.core.graphics.createBitmap
import kotlin.math.roundToInt

/**
 * Rasterizes Compose [ImageVector]s so the app's own (AirPods) icons can be used in RemoteViews.
 *
 * Everything is drawn in white; the widget tints the bitmap, which matches how Compose's `Icon`
 * applies a tint to the whole vector.
 */
object VectorBitmaps {
    private val cache = LruCache<String, Bitmap>(48)

    fun get(vector: ImageVector, heightPx: Int): Bitmap {
        val key = "${vector.name}@${System.identityHashCode(vector)}@$heightPx"
        cache.get(key)?.let { return it }

        val aspect = vector.defaultWidth.value / vector.defaultHeight.value
        val widthPx = (heightPx * aspect).roundToInt().coerceAtLeast(1)
        val bitmap = createBitmap(widthPx, heightPx)
        val canvas = Canvas(bitmap)
        canvas.scale(widthPx / vector.viewportWidth, heightPx / vector.viewportHeight)
        drawGroup(canvas, vector.root)

        cache.put(key, bitmap)
        return bitmap
    }

    private fun drawGroup(canvas: Canvas, group: VectorGroup) {
        val save = canvas.save()

        canvas.translate(group.translationX + group.pivotX, group.translationY + group.pivotY)
        canvas.rotate(group.rotation)
        canvas.scale(group.scaleX, group.scaleY)
        canvas.translate(-group.pivotX, -group.pivotY)

        if (group.clipPathData.isNotEmpty()) {
            canvas.clipPath(group.clipPathData.toPath().asAndroidPath())
        }

        for (node in group) {
            when (node) {
                is VectorGroup -> drawGroup(canvas, node)
                is VectorPath -> drawPath(canvas, node)
            }
        }

        canvas.restoreToCount(save)
    }

    private fun drawPath(canvas: Canvas, node: VectorPath) {
        val path = node.pathData.toPath().asAndroidPath().apply {
            fillType = if (node.pathFillType == PathFillType.EvenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        }

        node.fill?.let { brush ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = android.graphics.Color.WHITE
                alpha = (brush.alpha() * node.fillAlpha * 255).roundToInt().coerceIn(0, 255)
            }
            canvas.drawPath(path, paint)
        }

        node.stroke?.let { brush ->
            if (node.strokeLineWidth <= 0f) return@let
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = android.graphics.Color.WHITE
                alpha = (brush.alpha() * node.strokeAlpha * 255).roundToInt().coerceIn(0, 255)
                strokeWidth = node.strokeLineWidth
                strokeMiter = node.strokeLineMiter
                strokeCap = when (node.strokeLineCap) {
                    StrokeCap.Round -> Paint.Cap.ROUND
                    StrokeCap.Square -> Paint.Cap.SQUARE
                    else -> Paint.Cap.BUTT
                }
                strokeJoin = when (node.strokeLineJoin) {
                    StrokeJoin.Round -> Paint.Join.ROUND
                    StrokeJoin.Bevel -> Paint.Join.BEVEL
                    else -> Paint.Join.MITER
                }
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun androidx.compose.ui.graphics.Brush.alpha(): Float =
        (this as? SolidColor)?.value?.alpha ?: 1f
}
