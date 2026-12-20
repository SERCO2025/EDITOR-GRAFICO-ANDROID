package mx.serco.editorgrafico

import android.graphics.Bitmap

/**
 * Sesión transaccional de redimensionamiento para una o varias capas.
 *
 * Siempre calcula la vista previa desde los bitmaps originales, evitando
 * acumular pérdida de calidad al mover repetidamente los controles.
 * Las capas originales no se modifican hasta que el llamador acepta el resultado.
 */
class LayerTransformSession(
    private val originalLayers: List<RasterLayer>
) {
    private val selectedIds = originalLayers
        .filter { it.selected && !it.locked }
        .map { it.id }
        .toSet()

    private var previewLayers: List<RasterLayer> = originalLayers.toList()
    private var finished = false

    init {
        require(originalLayers.map { it.id }.distinct().size == originalLayers.size) {
            "Los identificadores de capa deben ser únicos."
        }
    }

    val canTransform: Boolean
        get() = !finished && selectedIds.isNotEmpty()

    /**
     * Genera una vista previa de escala horizontal y vertical independiente.
     * El punto de referencia es el centro del conjunto seleccionado, por lo
     * que las distancias relativas entre capas se conservan proporcionalmente.
     */
    fun previewScale(scaleX: Float, scaleY: Float): List<RasterLayer> {
        check(!finished) { "La sesión de transformación ya terminó." }
        require(scaleX.isFinite() && scaleY.isFinite() && scaleX > 0f && scaleY > 0f) {
            "Las escalas deben ser números finitos mayores que cero."
        }
        require(scaleX <= 100f && scaleY <= 100f) {
            "La escala máxima permitida en esta operación es 100."
        }

        if (selectedIds.isEmpty()) {
            previewLayers = originalLayers.toList()
            return previewLayers
        }

        val targets = originalLayers.filter { it.id in selectedIds }
        val left = targets.minOf { it.x }
        val top = targets.minOf { it.y }
        val right = targets.maxOf { it.x + it.width }
        val bottom = targets.maxOf { it.y + it.height }
        val pivotX = (left + right) / 2f
        val pivotY = (top + bottom) / 2f

        // Liberar las vistas previas anteriores: el documento original conserva
        // sus bitmaps y la composición de pantalla ya fue renderizada aparte.
        val originalById = originalLayers.associateBy { it.id }
        previewLayers.forEach { previous ->
            val original = originalById[previous.id]
            if (original != null && previous.bitmap !== original.bitmap &&
                !previous.bitmap.isRecycled
            ) {
                previous.bitmap.recycle()
            }
        }

        previewLayers = originalLayers.map { layer ->
            if (layer.id !in selectedIds) {
                layer
            } else {
                val newWidth = (layer.width * scaleX).toInt().coerceAtLeast(1)
                val newHeight = (layer.height * scaleY).toInt().coerceAtLeast(1)
                val scaledBitmap = Bitmap.createScaledBitmap(
                    layer.bitmap,
                    newWidth,
                    newHeight,
                    true
                )
                val centerX = layer.x + layer.width / 2f
                val centerY = layer.y + layer.height / 2f
                val transformedCenterX = pivotX + (centerX - pivotX) * scaleX
                val transformedCenterY = pivotY + (centerY - pivotY) * scaleY

                layer.copy(
                    bitmap = scaledBitmap,
                    x = transformedCenterX - newWidth / 2f,
                    y = transformedCenterY - newHeight / 2f
                )
            }
        }
        return previewLayers
    }

    /** Devuelve el resultado de la vista previa y cierra la sesión. */
    fun confirm(): List<RasterLayer> {
        check(!finished) { "La sesión de transformación ya terminó." }
        finished = true
        return previewLayers
    }

    /** Descarta la vista previa y devuelve exactamente las capas originales. */
    fun cancel(): List<RasterLayer> {
        check(!finished) { "La sesión de transformación ya terminó." }
        val originalById = originalLayers.associateBy { it.id }
        previewLayers.forEach { preview ->
            val original = originalById[preview.id]
            if (original != null && preview.bitmap !== original.bitmap &&
                !preview.bitmap.isRecycled
            ) {
                preview.bitmap.recycle()
            }
        }
        finished = true
        previewLayers = originalLayers.toList()
        return previewLayers
    }
}
