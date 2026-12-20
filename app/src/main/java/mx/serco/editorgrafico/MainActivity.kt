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

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val loaded = runCatching { loadBitmap(uri) }.getOrNull()
            if (loaded != null) {
                bitmap = loaded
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
                    .pointerInput(documentRevision, bitmap) {
                        var dragX = 0f
                        var dragY = 0f
                        detectDragGestures(
                            onDragStart = {
                                dragX = 0f
                                dragY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragX += dragAmount.x
                                dragY += dragAmount.y
                            },
                            onDragEnd = {
                                val activeDocument = document
                                val source = bitmap
                                if (activeDocument != null && source != null &&
                                    activeDocument.selectedLayers().isNotEmpty()
                                ) {
                                    val scaleX = size.width.toFloat() / source.width.toFloat()
                                    val scaleY = size.height.toFloat() / source.height.toFloat()
                                    val scale = minOf(scaleX, scaleY)
                                    if (scale > 0f && scale.isFinite()) {
                                        activeDocument.moveSelected(dragX / scale, dragY / scale)
                                        layers.clear()
                                        layers.addAll(activeDocument.layers)
                                        documentRevision++
                                    }
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val preview = composite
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
                    TextButton(onClick = {
                        val editorDocument = document ?: return@TextButton
                        editorDocument.selectAll(true)
                        layers.clear()
                        layers.addAll(editorDocument.layers)
                        documentRevision++
                    }) {
                        Text("Seleccionar todas")
                    }
                    TextButton(onClick = {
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
                    }, enabled = layers.any { it.selected }) {
                        Text("Duplicar")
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
