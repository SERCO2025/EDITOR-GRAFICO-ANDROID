package mx.serco.editorgrafico

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

enum class SelectionMode(val label: String) {
    RECTANGULAR("Rectangular"),
    ELIPTICA("Elíptica"),
    LIBRE("Libre"),
    POLIGONAL("Poligonal")
}

enum class SelectionSource(val label: String) {
    CAPAS_SELECCIONADAS("Capas seleccionadas"),
    TODAS_VISIBLES("Todas las capas visibles")
}

/** Región de selección expresada en coordenadas del lienzo del documento. */
data class PixelSelection(
    val mode: SelectionMode,
    val points: List<Pair<Float, Float>>
) {
    fun bounds(): RectF {
        require(points.isNotEmpty()) { "La selección no contiene puntos." }
        val xs = points.map { it.first }
        val ys = points.map { it.second }
        return RectF(xs.min(), ys.min(), xs.max(), ys.max())
    }

    fun toPath(): Path {
        require(points.isNotEmpty()) { "La selección no contiene puntos." }
        val path = Path()
        when (mode) {
            SelectionMode.RECTANGULAR, SelectionMode.ELIPTICA -> {
                val bounds = bounds()
                if (mode == SelectionMode.RECTANGULAR) path.addRect(bounds, Path.Direction.CW)
                else path.addOval(bounds, Path.Direction.CW)
            }
            SelectionMode.LIBRE, SelectionMode.POLIGONAL -> {
                path.moveTo(points.first().first, points.first().second)
                points.drop(1).forEach { path.lineTo(it.first, it.second) }
                path.close()
            }
        }
        return path
    }
}

/**
 * Extrae una región de las capas seleccionadas o de la composición visible.
 * El resultado es una sola capa nueva; las capas de origen no se modifican.
 */
fun EditorDocument.captureSelection(
    selection: PixelSelection,
    source: SelectionSource
): RasterLayer {
    val sourceLayers = when (source) {
        SelectionSource.CAPAS_SELECCIONADAS -> selectedLayers()
        SelectionSource.TODAS_VISIBLES -> layers.filter { it.visible && it.opacity > 0f }
    }.filter { it.visible && it.opacity > 0f && !it.bitmap.isRecycled }

    require(sourceLayers.isNotEmpty()) {
        if (source == SelectionSource.CAPAS_SELECCIONADAS)
            "Selecciona al menos una capa para capturar."
        else "No hay capas visibles para capturar."
    }

    val rawBounds = selection.bounds()
    val left = rawBounds.left.toInt().coerceIn(0, width)
    val top = rawBounds.top.toInt().coerceIn(0, height)
    val right = kotlin.math.ceil(rawBounds.right.toDouble()).toInt().coerceIn(0, width)
    val bottom = kotlin.math.ceil(rawBounds.bottom.toDouble()).toInt().coerceIn(0, height)
    require(right > left && bottom > top) { "La selección tiene un área demasiado pequeña." }

    val output = Bitmap.createBitmap(right - left, bottom - top, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.translate(-left.toFloat(), -top.toFloat())
    canvas.clipPath(selection.toPath())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    sourceLayers.forEach { layer ->
        paint.alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(layer.bitmap, layer.x, layer.y, paint)
    }

    val id = System.nanoTime().coerceAtLeast(1L)
    val name = when (source) {
        SelectionSource.CAPAS_SELECCIONADAS -> "Captura de capas seleccionadas"
        SelectionSource.TODAS_VISIBLES -> "Captura de contenido visible"
    }
    return RasterLayer(
        id = id,
        name = name,
        bitmap = output,
        x = left.toFloat(),
        y = top.toFloat(),
        selected = true
    )
}
