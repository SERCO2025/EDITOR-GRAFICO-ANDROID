package mx.serco.editorgrafico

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

private data class EditorLayer(
    val id: Long,
    val name: String,
    val width: Int,
    val height: Int,
    val isSelected: Boolean = false
)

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
    loadBitmap: (Uri) -> android.graphics.Bitmap?
) {
    var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var panelExpanded by remember { mutableStateOf(true) }
    val layers = remember { mutableStateListOf<EditorLayer>() }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val loaded = runCatching { loadBitmap(uri) }.getOrNull()
            if (loaded != null) {
                bitmap = loaded
                layers.clear()
                layers.add(
                    EditorLayer(
                        id = System.currentTimeMillis(),
                        name = "Imagen original",
                        width = loaded.width,
                        height = loaded.height,
                        isSelected = true
                    )
                )
            }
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
                Text("Prototipo V0.1", style = MaterialTheme.typography.bodySmall)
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
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                val currentBitmap = bitmap
                if (currentBitmap != null) {
                    Image(
                        bitmap = currentBitmap.asImageBitmap(),
                        contentDescription = "Imagen abierta en el lienzo",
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
                "Tamaño: ${it.width} × ${it.height} px",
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
                    "${layers.count { it.isSelected }} seleccionada(s)",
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
                LazyColumn(modifier = Modifier.height(132.dp)) {
                    items(layers, key = { it.id }) { layer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = layer.isSelected,
                                onCheckedChange = { checked ->
                                    val index = layers.indexOfFirst { it.id == layer.id }
                                    if (index >= 0) {
                                        layers[index] = layers[index].copy(isSelected = checked)
                                    }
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
