package mx.serco.editorgrafico

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.util.concurrent.atomic.AtomicLong

/**
 * Modelo raster independiente de una capa del documento.
 *
 * Cada capa conserva su propio bitmap, posición, visibilidad y opacidad.
 * Las coordenadas se expresan en píxeles del documento, no en píxeles de pantalla.
 */
data class RasterLayer(
    val id: Long,
    val name: String,
    val bitmap: Bitmap,
    val x: Float = 0f,
    val y: Float = 0f,
    val opacity: Float = 1f,
    val visible: Boolean = true,
    val selected: Boolean = false,
    val locked: Boolean = false
) {
    init {
        require(name.isNotBlank()) { "El nombre de la capa no puede estar vacío." }
        require(!bitmap.isRecycled) { "No se puede crear una capa con un bitmap liberado." }
        require(opacity in 0f..1f) { "La opacidad debe estar entre 0 y 1." }
    }

    val width: Int get() = bitmap.width
    val height: Int get() = bitmap.height
}

/**
 * Documento editable con lienzo propio y capas raster no acopladas entre sí.
 *
 * El orden de la lista es de abajo hacia arriba: el último elemento se dibuja encima.
 */
class EditorDocument(
    val width: Int,
    val height: Int,
    initialLayers: List<RasterLayer> = emptyList()
) {
    private val mutableLayers = initialLayers.toMutableList()

    val layers: List<RasterLayer>
        get() = mutableLayers.toList()

    init {
        require(width > 0 && height > 0) { "El lienzo debe tener dimensiones positivas." }
        require(mutableLayers.map { it.id }.distinct().size == mutableLayers.size) {
            "Los identificadores de capa deben ser únicos."
        }
    }

    fun addLayer(layer: RasterLayer) {
        require(mutableLayers.none { it.id == layer.id }) {
            "Ya existe una capa con ese identificador."
        }
        mutableLayers.add(layer)
    }

    fun replaceLayer(updated: RasterLayer) {
        val index = mutableLayers.indexOfFirst { it.id == updated.id }
        require(index >= 0) { "No existe la capa que se intenta modificar." }
        mutableLayers[index] = updated
    }

    fun setSelected(layerId: Long, selected: Boolean) {
        val index = mutableLayers.indexOfFirst { it.id == layerId }
        require(index >= 0) { "No existe la capa que se intenta seleccionar." }
        mutableLayers[index] = mutableLayers[index].copy(selected = selected)
    }

    fun selectAll(selected: Boolean) {
        for (index in mutableLayers.indices) {
            mutableLayers[index] = mutableLayers[index].copy(selected = selected)
        }
    }

    fun selectedLayers(): List<RasterLayer> =
        mutableLayers.filter { it.selected }

    /**
     * Desplaza todas las capas seleccionadas con el mismo vector.
     * Las capas bloqueadas y las no seleccionadas permanecen intactas.
     */
    fun moveSelected(deltaX: Float, deltaY: Float) {
        require(deltaX.isFinite() && deltaY.isFinite()) {
            "El desplazamiento debe ser un número finito."
        }
        for (index in mutableLayers.indices) {
            val layer = mutableLayers[index]
            if (layer.selected && !layer.locked) {
                mutableLayers[index] = layer.copy(x = layer.x + deltaX, y = layer.y + deltaY)
            }
        }
    }

    /**
     * Duplica las capas seleccionadas en una nueva capa por cada original.
     * Cada duplicado recibe una copia mutable de sus píxeles y conserva
     * posición, opacidad y visibilidad. El original no se modifica.
     */
    fun duplicateSelected(): List<RasterLayer> {
        val originals = selectedLayers()
        val copies = originals.map { original ->
            val copiedBitmap = original.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                ?: throw IllegalStateException("No fue posible duplicar los píxeles de la capa.")
            RasterLayer(
                id = nextLayerId(),
                name = "${original.name} copia",
                bitmap = copiedBitmap,
                x = original.x,
                y = original.y,
                opacity = original.opacity,
                visible = original.visible,
                selected = true,
                locked = false
            )
        }
        if (copies.isNotEmpty()) {
            for (index in mutableLayers.indices) {
                if (mutableLayers[index].selected) {
                    mutableLayers[index] = mutableLayers[index].copy(selected = false)
                }
            }
            mutableLayers.addAll(copies)
        }
        return copies
    }

    /**
     * Genera una imagen compuesta sin aplanar ni modificar las capas originales.
     * El fondo del resultado permanece transparente donde no hay píxeles.
     */
    fun renderComposite(): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        mutableLayers.forEach { layer ->
            if (layer.visible && !layer.bitmap.isRecycled && layer.opacity > 0f) {
                paint.alpha = (layer.opacity * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(layer.bitmap, layer.x, layer.y, paint)
            }
        }
        return output
    }

    companion object {
        private val idGenerator = AtomicLong(System.currentTimeMillis())

        private fun nextLayerId(): Long = idGenerator.incrementAndGet()
    }
}
