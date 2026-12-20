package mx.serco.editorgrafico

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asImageBitmap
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

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val loaded = runCatching { loadBitmap(uri) }.getOrNull()
            if (loaded != null) {
                transformSession?.cancel()
                transformSession = null
                transformPreview = null
                bitmap = loaded
                scaleX = 1f
                scaleY = 1f
                scaleXPercentText = "100"
                scaleYPercentText = "100"
                flipHorizontal = false
                flipVertical = false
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
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Editor gráfico", style = MaterialTheme.typography.titleLarge)
                Text("Prototipo V0.2 · Capas raster", style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { imagePicker.launch("image/*") }) {
                Text("Abrir imagen")
            }
        }

        Spacer(Modifier.height(12.dp))

        Card(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(8.dp)
                    .pointerInput(documentRevision, bitmap, transformSession) {
                        var dragX = 0f
                        var dragY = 0f
                        var dragScale = 1f
                        detectDragGestures(
                            onDragStart = {
                                dragX = 0f
                                dragY = 0f
                                val source = bitmap
                                if (source != null) {
                                    val scaleX = size.width.toFloat() / source.width.toFloat()
                                    val scaleY = size.height.toFloat() / source.height.toFloat()
                                    dragScale = minOf(scaleX, scaleY)
                                }
                                dragPreviewLayers = null
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragX += dragAmount.x
                                dragY += dragAmount.y
                                val source = bitmap
                                val activeDocument = document
                                if (transformSession == null && source != null &&
                                    activeDocument != null && dragScale > 0f && dragScale.isFinite() &&
                                    activeDocument.selectedLayers().any { !it.locked }
                                ) {
                                    val previewDocument = EditorDocument(
                                        source.width,
                                        source.height,
                                        layers.toList()
                                    )
                                    previewDocument.moveSelected(dragX / dragScale, dragY / dragScale)
                                    dragPreviewLayers = previewDocument.layers
                                }
                            },
                            onDragEnd = {
                                val activeDocument = document
                                if (transformSession == null && activeDocument != null &&
                                    dragScale > 0f && dragScale.isFinite() &&
                                    activeDocument.selectedLayers().any { !it.locked }
                                ) {
                                    activeDocument.moveSelected(dragX / dragScale, dragY / dragScale)
                                    layers.clear()
                                    layers.addAll(activeDocument.layers)
                                    documentRevision++
                                }
                                dragPreviewLayers = null
                            },
                            onDragCancel = {
                                dragPreviewLayers = null
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val preview = dragPreviewComposite ?: previewComposite ?: composite
                if (preview != null) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = "Composición de las capas del documento",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text("Abre una imagen para comenzar")
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        bitmap?.let {
            Text(
                "Lienzo: ${it.width} × ${it.height} px",
                style = MaterialTheme.typography.bodyMedium
            )
        } ?: Text("Lienzo sin imagen", style = MaterialTheme.typography.bodyMedium)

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
                    TextButton(enabled = transformSession == null, onClick = {
                        val editorDocument = document ?: return@TextButton
                        editorDocument.selectAll(true)
                        layers.clear()
                        layers.addAll(editorDocument.layers)
                        documentRevision++
                    }) {
                        Text("Seleccionar todas")
                    }
                    TextButton(enabled = transformSession == null, onClick = {
                        val editorDocument = document ?: return@TextButton
                        editorDocument.selectAll(false)
                        layers.clear()
                        layers.addAll(editorDocument.layers)
                        documentRevision++
                    }) {
                        Text("Deseleccionar")
                    }
                    TextButton(onClick = {
                        val editorDocument = document ?: return@TextButton
                        val copies = editorDocument.duplicateSelected()
                        if (copies.isNotEmpty()) {
                            layers.clear()
                            layers.addAll(editorDocument.layers)
                            documentRevision++
                        }
                    }, enabled = transformSession == null && layers.any { it.selected }) {
                        Text("Duplicar")
                    }
                }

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
