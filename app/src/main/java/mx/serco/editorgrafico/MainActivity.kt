package mx.serco.editorgrafico

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                EditorHome(
                    loadBitmap = { uri ->
                        contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun EditorHome(
    loadBitmap: (Uri) -> Bitmap?
) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var panelExpanded by remember { mutableStateOf(true) }
    var fileMenuExpanded by remember { mutableStateOf(false) }
    var editMenuExpanded by remember { mutableStateOf(false) }
    var layersMenuExpanded by remember { mutableStateOf(false) }
    var importAsLayer by remember { mutableStateOf(false) }
    val layers = remember { mutableStateListOf<RasterLayer>() }
    var documentRevision by remember { mutableStateOf(0) }
    var transformSession by remember { mutableStateOf<LayerTransformSession?>(null) }
    var transformPreview by remember { mutableStateOf<List<RasterLayer>?>(null) }
    var dragPreviewLayers by remember { mutableStateOf<List<RasterLayer>?>(null) }
    var scaleX by remember { mutableStateOf(1f) }
    var scaleY by remember { mutableStateOf(1f) }
    var scaleXPercentText by remember { mutableStateOf("100") }
    var scaleYPercentText by remember { mutableStateOf("100") }
    var flipHorizontal by remember { mutableStateOf(false) }
    var flipVertical by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf<SelectionMode?>(null) }
    var selectionSource by remember { mutableStateOf(SelectionSource.CAPAS_SELECCIONADAS) }
    var selectionPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var pixelSelection by remember { mutableStateOf<PixelSelection?>(null) }
    var moveToolActive by remember { mutableStateOf(false) }
    var panToolActive by remember { mutableStateOf(false) }
    var selectionMessage by remember { mutableStateOf("") }
    var zoomScale by remember { mutableStateOf(1f) }
    var zoomPanX by remember { mutableStateOf(0f) }
    var zoomPanY by remember { mutableStateOf(0f) }
    val currentZoomPanX by rememberUpdatedState(zoomPanX)
    val currentZoomPanY by rememberUpdatedState(zoomPanY)

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val loaded = runCatching { loadBitmap(uri) }.getOrNull()
            if (loaded != null) {
                transformSession?.cancel()
                transformSession = null
                transformPreview = null
                if (importAsLayer && bitmap != null) {
                    val nextId = (layers.maxOfOrNull { it.id } ?: 0L) + 1L
                    layers.add(RasterLayer(id = nextId, name = "Imagen importada", bitmap = loaded, selected = true))
                    importAsLayer = false
                    documentRevision++
                    return@rememberLauncherForActivityResult
                }
                importAsLayer = false
                bitmap = loaded
                zoomScale = 1f
                zoomPanX = 0f
                zoomPanY = 0f
                scaleX = 1f
                scaleY = 1f
                scaleXPercentText = "100"
                scaleYPercentText = "100"
                flipHorizontal = false
                flipVertical = false
                selectionMode = null
                selectionPoints = emptyList()
                pixelSelection = null
                moveToolActive = false
                panToolActive = false
                selectionMessage = ""
                layers.clear()
                layers.add(
                    RasterLayer(
                        id = System.currentTimeMillis(),
                        name = "Imagen original",
                        bitmap = loaded,
                        selected = true
                    )
                )
                documentRevision++
            }
        }
    }

    val document = remember(bitmap, layers.toList(), documentRevision) {
        bitmap?.let { source ->
            EditorDocument(
                width = source.width,
                height = source.height,
                initialLayers = layers.toList()
            )
        }
    }

    val composite = remember(document, documentRevision) {
        document?.renderComposite()
    }
    val previewComposite = remember(transformPreview, bitmap) {
        val source = bitmap
        val previewLayers = transformPreview
        if (source != null && previewLayers != null) {
            EditorDocument(source.width, source.height, previewLayers).renderComposite()
        } else {
            null
        }
    }

    val dragPreviewComposite = remember(dragPreviewLayers, bitmap) {
        val source = bitmap
        val previewLayers = dragPreviewLayers
        if (source != null && previewLayers != null) {
            EditorDocument(source.width, source.height, previewLayers).renderComposite()
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                TextButton(onClick = { fileMenuExpanded = true }) { Text("☰ Archivo") }
                DropdownMenu(expanded = fileMenuExpanded, onDismissRequest = { fileMenuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Nuevo trabajo") }, onClick = {
                        fileMenuExpanded = false
                        transformSession?.cancel(); transformSession = null; transformPreview = null
                        bitmap = null; layers.clear(); selectionPoints = emptyList(); pixelSelection = null
                        selectionMode = null; moveToolActive = false; panToolActive = false; selectionMessage = ""; documentRevision++
                    })
                    DropdownMenuItem(text = { Text("Abrir imagen…") }, onClick = {
                        fileMenuExpanded = false; importAsLayer = false; imagePicker.launch("image/*")
                    })
                    DropdownMenuItem(text = { Text("Importar imagen como capa…") }, onClick = {
                        fileMenuExpanded = false; importAsLayer = true; imagePicker.launch("image/*")
                    })
                    Divider()
                    DropdownMenuItem(enabled = false, text = { Text("Guardar") }, onClick = { })
                    DropdownMenuItem(enabled = false, text = { Text("Guardar como…") }, onClick = { })
                    DropdownMenuItem(enabled = false, text = { Text("Exportar imagen…") }, onClick = { })
                }
            }
            Box {
                TextButton(onClick = { editMenuExpanded = true }) { Text("Edición") }
                DropdownMenu(expanded = editMenuExpanded, onDismissRequest = { editMenuExpanded = false }) {
                    DropdownMenuItem(enabled = false, text = { Text("Deshacer") }, onClick = { })
                    DropdownMenuItem(enabled = false, text = { Text("Rehacer") }, onClick = { })
                    Divider()
                    DropdownMenuItem(text = { Text("Selección rectangular") }, onClick = {
                        editMenuExpanded = false; selectionMode = SelectionMode.RECTANGULAR; selectionPoints = emptyList(); pixelSelection = null; moveToolActive = false; panToolActive = false; selectionMessage = ""
                    })
                    DropdownMenuItem(text = { Text("Selección elíptica") }, onClick = {
                        editMenuExpanded = false; selectionMode = SelectionMode.ELIPTICA; selectionPoints = emptyList(); pixelSelection = null; moveToolActive = false; panToolActive = false; selectionMessage = ""
                    })
                    DropdownMenuItem(text = { Text("Selección libre") }, onClick = {
                        editMenuExpanded = false; selectionMode = SelectionMode.LIBRE; selectionPoints = emptyList(); pixelSelection = null; moveToolActive = false; panToolActive = false; selectionMessage = ""
                    })
                    DropdownMenuItem(text = { Text("Selección poligonal") }, onClick = {
                        editMenuExpanded = false; selectionMode = SelectionMode.POLIGONAL; selectionPoints = emptyList(); pixelSelection = null; moveToolActive = false; panToolActive = false; selectionMessage = ""
                    })
                    DropdownMenuItem(text = { Text("Mover") }, enabled = transformSession == null && layers.any { it.selected && !it.locked }, onClick = {
                        editMenuExpanded = false; selectionMode = null; moveToolActive = true; panToolActive = false; selectionPoints = emptyList(); pixelSelection = null
                    })
                    DropdownMenuItem(text = { Text("Duplicar capas") }, enabled = transformSession == null && layers.any { it.selected }, onClick = {
                        editMenuExpanded = false
                        val activeDocument = document
                        if (activeDocument != null && activeDocument.duplicateSelected().isNotEmpty()) {
                            layers.clear(); layers.addAll(activeDocument.layers); documentRevision++
                        }
                    })
                    DropdownMenuItem(text = { Text("Transformar") }, enabled = transformSession == null && layers.any { it.selected && !it.locked }, onClick = {
                        editMenuExpanded = false
                        val session = LayerTransformSession(layers.toList())
                        transformSession = session; scaleX = 1f; scaleY = 1f
                        scaleXPercentText = "100"; scaleYPercentText = "100"
                        flipHorizontal = false; flipVertical = false
                        transformPreview = session.previewTransform(1f, 1f, false, false)
                    })
                }
            }
            Box {
                TextButton(onClick = { layersMenuExpanded = true }) { Text("Capas") }
                DropdownMenu(expanded = layersMenuExpanded, onDismissRequest = { layersMenuExpanded = false }) {
                    DropdownMenuItem(text = { Text(if (panelExpanded) "Ocultar panel de capas" else "Mostrar panel de capas") }, onClick = {
                        layersMenuExpanded = false; panelExpanded = !panelExpanded
                    })
                    DropdownMenuItem(text = { Text("Seleccionar todas") }, enabled = layers.isNotEmpty() && transformSession == null, onClick = {
                        layersMenuExpanded = false
                        document?.let { it.selectAll(true); layers.clear(); layers.addAll(it.layers); documentRevision++ }
                    })
                    DropdownMenuItem(text = { Text("Deseleccionar todas") }, enabled = layers.isNotEmpty() && transformSession == null, onClick = {
                        layersMenuExpanded = false
                        document?.let { it.selectAll(false); layers.clear(); layers.addAll(it.layers); documentRevision++ }
                    })
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Editor gráfico", style = MaterialTheme.typography.titleLarge)
                Text("Prototipo V0.3 · Navegación por menús", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        Card(modifier = Modifier.height(280.dp).fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(8.dp)
                    .pointerInput(zoomScale) {
                        detectTransformGestures { centroid, pan, zoomChange, _ ->
                            val nextZoom = (zoomScale * zoomChange).coerceIn(0.25f, 8f)
                            val factor = nextZoom / zoomScale
                            zoomPanX = centroid.x - size.width / 2f -
                                (centroid.x - size.width / 2f - zoomPanX) * factor + pan.x
                            zoomPanY = centroid.y - size.height / 2f -
                                (centroid.y - size.height / 2f - zoomPanY) * factor + pan.y
                            zoomScale = nextZoom
                        }
                    }
                    .pointerInput(documentRevision, bitmap, transformSession, selectionMode, moveToolActive, panToolActive, zoomScale) {
                        var dragX = 0f
                        var dragY = 0f
                        var dragScale = 1f
                        var imageOffsetX = 0f
                        var imageOffsetY = 0f
                        var startPoint: Pair<Float, Float>? = null
                        fun documentPoint(x: Float, y: Float): Pair<Float, Float>? {
                            val source = bitmap ?: return null
                            if (dragScale <= 0f) return null
                            return Pair(
                                ((x - imageOffsetX) / dragScale).coerceIn(0f, source.width.toFloat()),
                                ((y - imageOffsetY) / dragScale).coerceIn(0f, source.height.toFloat())
                            )
                        }
                        detectDragGestures(
                            onDragStart = { offset ->
                                dragX = 0f
                                dragY = 0f
                                val source = bitmap
                                if (source != null) {
                                    val fitScale = minOf(size.width.toFloat() / source.width, size.height.toFloat() / source.height)
                                    dragScale = fitScale * zoomScale
                                    val baseOffsetX = (size.width - source.width * fitScale) / 2f
                                    val baseOffsetY = (size.height - source.height * fitScale) / 2f
                                    imageOffsetX = size.width / 2f + currentZoomPanX + zoomScale * (baseOffsetX - size.width / 2f)
                                    imageOffsetY = size.height / 2f + currentZoomPanY + zoomScale * (baseOffsetY - size.height / 2f)
                                }
                                dragPreviewLayers = null
                                if (selectionMode != null && selectionMode != SelectionMode.POLIGONAL) {
                                    startPoint = documentPoint(offset.x, offset.y)
                                    startPoint?.let { selectionPoints = listOf(it, it) }
                                    pixelSelection = null
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (panToolActive) {
                                    zoomPanX += dragAmount.x
                                    zoomPanY += dragAmount.y
                                } else if (selectionMode != null && selectionMode != SelectionMode.POLIGONAL) {
                                    val start = startPoint
                                    val end = documentPoint(change.position.x, change.position.y)
                                    if (start != null && end != null) {
                                        selectionPoints = if (selectionMode == SelectionMode.LIBRE) {
                                            selectionPoints + end
                                        } else listOf(start, end)
                                    }
                                } else if (selectionMode == null && moveToolActive) {
                                    dragX += dragAmount.x
                                    dragY += dragAmount.y
                                    val source = bitmap
                                    val activeDocument = document
                                    if (transformSession == null && source != null && activeDocument != null &&
                                        dragScale > 0f && dragScale.isFinite() &&
                                        activeDocument.selectedLayers().any { !it.locked }
                                    ) {
                                        val previewDocument = EditorDocument(source.width, source.height, layers.toList())
                                        previewDocument.moveSelected(dragX / dragScale, dragY / dragScale)
                                        dragPreviewLayers = previewDocument.layers
                                    }
                                }
                            },
                            onDragEnd = {
                                if (panToolActive) {
                                    // El desplazamiento del lienzo ya se aplicó durante el arrastre.
                                } else if (selectionMode != null && selectionMode != SelectionMode.POLIGONAL) {
                                    if (selectionPoints.size >= 2) pixelSelection = PixelSelection(selectionMode!!, selectionPoints)
                                } else if (selectionMode == null && moveToolActive) {
                                    val activeDocument = document
                                    if (transformSession == null && activeDocument != null && dragScale > 0f &&
                                        dragScale.isFinite() && activeDocument.selectedLayers().any { !it.locked }
                                    ) {
                                        activeDocument.moveSelected(dragX / dragScale, dragY / dragScale)
                                        layers.clear()
                                        layers.addAll(activeDocument.layers)
                                        documentRevision++
                                    }
                                }
                                dragPreviewLayers = null
                            },
                            onDragCancel = { dragPreviewLayers = null }
                        )
                    }
                    .pointerInput(documentRevision, bitmap, selectionMode) {
                        if (selectionMode == SelectionMode.POLIGONAL) {
                            detectTapGestures { offset ->
                                val source = bitmap
                                if (source != null) {
                                    val fitScale = minOf(size.width.toFloat() / source.width, size.height.toFloat() / source.height)
                                    val scale = fitScale * zoomScale
                                    val baseOffsetX = (size.width - source.width * fitScale) / 2f
                                    val baseOffsetY = (size.height - source.height * fitScale) / 2f
                                    val offsetX = size.width / 2f + zoomPanX + zoomScale * (baseOffsetX - size.width / 2f)
                                    val offsetY = size.height / 2f + zoomPanY + zoomScale * (baseOffsetY - size.height / 2f)
                                    val point = Pair(
                                        ((offset.x - offsetX) / scale).coerceIn(0f, source.width.toFloat()),
                                        ((offset.y - offsetY) / scale).coerceIn(0f, source.height.toFloat())
                                    )
                                    selectionPoints = selectionPoints + point
                                    pixelSelection = null
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val preview = dragPreviewComposite ?: previewComposite ?: composite
                if (preview != null) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = "Composición de las capas del documento",
                        modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = zoomScale, scaleY = zoomScale, translationX = zoomPanX, translationY = zoomPanY),
                        contentScale = ContentScale.Fit
                    )
                    val source = bitmap
                    if (source != null && selectionPoints.isNotEmpty()) {
                        Canvas(Modifier.fillMaxSize().graphicsLayer(scaleX = zoomScale, scaleY = zoomScale, translationX = zoomPanX, translationY = zoomPanY)) {
                            val fitScale = minOf(size.width / source.width, size.height / source.height)
                            val offsetX = (size.width - source.width * fitScale) / 2f
                            val offsetY = (size.height - source.height * fitScale) / 2f
                            val path = ComposePath()
                            selectionPoints.forEachIndexed { index, point ->
                                val x = offsetX + point.first * fitScale
                                val y = offsetY + point.second * fitScale
                                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            if (selectionMode == SelectionMode.RECTANGULAR || selectionMode == SelectionMode.ELIPTICA) {
                                val first = selectionPoints.first()
                                val last = selectionPoints.last()
                                val left = offsetX + minOf(first.first, last.first) * fitScale
                                val top = offsetY + minOf(first.second, last.second) * fitScale
                                val right = offsetX + maxOf(first.first, last.first) * fitScale
                                val bottom = offsetY + maxOf(first.second, last.second) * fitScale
                                if (selectionMode == SelectionMode.RECTANGULAR) path.addRect(androidx.compose.ui.geometry.Rect(left, top, right, bottom), androidx.compose.ui.graphics.Path.Direction.Clockwise)
                                else path.addOval(androidx.compose.ui.geometry.Rect(left, top, right, bottom))
                            } else if (selectionPoints.size > 2) path.close()
                            drawPath(path, Color(0xFFFFD54F), style = Stroke(width = 2.dp.toPx()))
                        }
                    }
                } else {
                    Text("Abre una imagen para comenzar")
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Zoom", style = MaterialTheme.typography.titleSmall)
                    Text("${(zoomScale * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = { zoomScale = (zoomScale / 1.25f).coerceAtLeast(0.25f) }) { Text("−") }
                    TextButton(onClick = { zoomScale = (zoomScale * 1.25f).coerceAtMost(8f) }) { Text("+") }
                    TextButton(onClick = { zoomScale = 1f; zoomPanX = 0f; zoomPanY = 0f }) { Text("Ajustar") }
                }
                Slider(
                    value = zoomScale,
                    onValueChange = { zoomScale = it },
                    valueRange = 0.25f..8f
                )
                TextButton(onClick = {
                    panToolActive = !panToolActive
                    if (panToolActive) {
                        selectionMode = null
                        moveToolActive = false
                    }
                }) {
                    Text(if (panToolActive) "✓ Mano activa" else "Mano: desplazar lienzo")
                }
                Text(
                    if (panToolActive) {
                        "Arrastra con un dedo para recorrer distintas zonas de la imagen. Pulsa Mano otra vez para salir."
                    } else {
                        "Pellizca con dos dedos para acercar o alejar; arrastra con dos dedos para desplazarte. Activa Mano para desplazarte con un dedo."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        bitmap?.let {
            Text(
                "Lienzo: ${it.width} × ${it.height} px",
                style = MaterialTheme.typography.bodyMedium
            )
        } ?: Text("Lienzo sin imagen", style = MaterialTheme.typography.bodyMedium)

        if (selectionMode != null || pixelSelection != null || moveToolActive) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when {
                            moveToolActive -> "Herramienta Mover"
                            pixelSelection != null -> "Selección lista"
                            else -> "Herramienta Selección ${selectionMode?.label.orEmpty()}"
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        when {
                            moveToolActive -> "Arrastra sobre el lienzo para mover la(s) capa(s) seleccionada(s)."
                            selectionMode == SelectionMode.POLIGONAL -> "Toca el lienzo para añadir vértices y cierra el contorno."
                            pixelSelection != null -> "Duplica únicamente el área delimitada. El exterior quedará transparente y el original se conservará."
                            else -> "Arrastra sobre el lienzo para definir el área que deseas duplicar."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (selectionMode != null || pixelSelection != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            SelectionSource.values().forEach { source ->
                                TextButton(onClick = { selectionSource = source }) {
                                    Text(if (selectionSource == source) "✓ ${source.label}" else source.label)
                                }
                            }
                        }
                        if (selectionMode == SelectionMode.POLIGONAL) {
                            TextButton(
                                enabled = selectionPoints.size >= 3,
                                onClick = {
                                    pixelSelection = PixelSelection(SelectionMode.POLIGONAL, selectionPoints)
                                    selectionMessage = ""
                                }
                            ) { Text("Cerrar polígono") }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = transformSession == null && pixelSelection != null && document != null,
                                onClick = {
                                    val activeDocument = document ?: return@Button
                                    val selection = pixelSelection ?: return@Button
                                    runCatching { activeDocument.captureSelection(selection, selectionSource) }
                                        .onSuccess { captured ->
                                            val updated = activeDocument.layers.map { it.copy(selected = false) } + captured
                                            layers.clear()
                                            layers.addAll(updated)
                                            selectionPoints = emptyList()
                                            pixelSelection = null
                                            selectionMode = null
                                            moveToolActive = true
                                            selectionMessage = "Selección duplicada como una capa independiente."
                                            documentRevision++
                                        }
                                        .onFailure { error ->
                                            selectionMessage = error.message ?: "No se pudo duplicar la selección."
                                        }
                                }
                            ) { Text("Duplicar selección") }
                            TextButton(
                                enabled = transformSession == null,
                                onClick = {
                                    selectionMode = null
                                    selectionPoints = emptyList()
                                    pixelSelection = null
                                    moveToolActive = false
                                    selectionMessage = ""
                                }
                            ) { Text("Deseleccionar") }
                        }
                    }
                    if (!moveToolActive) {
                        TextButton(
                            enabled = transformSession == null && layers.any { it.selected && !it.locked },
                            onClick = {
                                selectionMode = null
                                moveToolActive = true
                                selectionPoints = emptyList()
                                pixelSelection = null
                                selectionMessage = ""
                            }
                        ) { Text("Activar herramienta Mover") }
                    } else {
                        TextButton(onClick = { moveToolActive = false }) { Text("Salir de Mover") }
                    }
                    if (selectionMessage.isNotBlank()) {
                        Text(selectionMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Divider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Capas (${layers.size})", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${layers.count { it.selected }} seleccionada(s)",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(onClick = { panelExpanded = !panelExpanded }) {
                Text(if (panelExpanded) "Plegar" else "Desplegar")
            }
        }

        if (panelExpanded) {
            if (layers.isEmpty()) {
                Text("Las capas del documento aparecerán aquí.")
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        enabled = transformSession == null && layers.any { it.selected && !it.locked },
                        onClick = {
                            val session = LayerTransformSession(layers.toList())
                            transformSession = session
                            scaleX = 1f
                            scaleY = 1f
                            scaleXPercentText = "100"
                            scaleYPercentText = "100"
                            flipHorizontal = false
                            flipVertical = false
                            transformPreview = session.previewTransform(scaleX, scaleY, false, false)
                        }
                    ) {
                        Text("Transformar")
                    }
                }

                transformSession?.let { session ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Vista previa de transformación", style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Ancho", modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = scaleXPercentText,
                                    onValueChange = { input ->
                                        val numericInput = input.filter { it.isDigit() }.take(3)
                                        scaleXPercentText = numericInput
                                        val percent = numericInput.toIntOrNull()
                                        if (percent != null && percent in 10..300) {
                                            scaleX = percent / 100f
                                            transformPreview = session.previewTransform(scaleX, scaleY, flipHorizontal, flipVertical)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text("%") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }
                            Slider(
                                value = scaleX,
                                onValueChange = { value ->
                                    scaleX = value
                                    scaleXPercentText = (value * 100).toInt().toString()
                                    transformPreview = session.previewTransform(scaleX, scaleY, flipHorizontal, flipVertical)
                                },
                                valueRange = 0.1f..3f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Alto", modifier = Modifier.weight(1f))
                                OutlinedTextField(
                                    value = scaleYPercentText,
                                    onValueChange = { input ->
                                        val numericInput = input.filter { it.isDigit() }.take(3)
                                        scaleYPercentText = numericInput
                                        val percent = numericInput.toIntOrNull()
                                        if (percent != null && percent in 10..300) {
                                            scaleY = percent / 100f
                                            transformPreview = session.previewTransform(scaleX, scaleY, flipHorizontal, flipVertical)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text("%") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    flipHorizontal = !flipHorizontal
                                    transformPreview = session.previewTransform(
                                        scaleX, scaleY, flipHorizontal, flipVertical
                                    )
                                }) {
                                    Text(if (flipHorizontal) "Volteo horizontal: Sí" else "Voltear horizontal")
                                }
                                TextButton(onClick = {
                                    flipVertical = !flipVertical
                                    transformPreview = session.previewTransform(
                                        scaleX, scaleY, flipHorizontal, flipVertical
                                    )
                                }) {
                                    Text(if (flipVertical) "Volteo vertical: Sí" else "Voltear vertical")
                                }
                            }
                            Slider(
                                value = scaleY,
                                onValueChange = { value ->
                                    scaleY = value
                                    scaleYPercentText = (value * 100).toInt().toString()
                                    transformPreview = session.previewTransform(scaleX, scaleY, flipHorizontal, flipVertical)
                                },
                                valueRange = 0.1f..3f
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val confirmed = session.confirm()
                                    layers.clear()
                                    layers.addAll(confirmed)
                                    transformSession = null
                                    transformPreview = null
                                    flipHorizontal = false
                                    flipVertical = false
                                    documentRevision++
                                }) {
                                    Text("Aceptar cambios")
                                }
                                TextButton(onClick = {
                                    session.cancel()
                                    transformSession = null
                                    transformPreview = null
                                    flipHorizontal = false
                                    flipVertical = false
                                }) {
                                    Text("Cancelar")
                                }
                            }
                        }
                    }
                }

                LazyColumn(modifier = Modifier.height(132.dp)) {
                    items(layers, key = { it.id }) { layer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = layer.selected,
                                enabled = transformSession == null,
                                onCheckedChange = { checked ->
                                    val editorDocument = document ?: return@Checkbox
                                    editorDocument.setSelected(layer.id, checked)
                                    layers.clear()
                                    layers.addAll(editorDocument.layers)
                                    documentRevision++
                                }
                            )
                            Column {
                                Text(layer.name)
                                Text(
                                    "${layer.width} × ${layer.height} px",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
