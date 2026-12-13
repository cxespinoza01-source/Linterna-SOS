package com.example.morsechat

import android.content.Context
import android.hardware.camera2.CameraManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------- 1. Tabla Morse ----------
val MORSE = mapOf(
    'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
    'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
    'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
    'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
    'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
    'Z' to "--..",
    '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-",
    '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.",
    '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '!' to "-.-.--",
    '/' to "-..-.", '-' to "-....-", '@' to ".--.-."
)

// Quita tildes y convierte Ñ -> N para poder transmitir texto en español
fun normalizar(texto: String): String =
    java.text.Normalizer.normalize(texto.uppercase(), java.text.Normalizer.Form.NFD)
        .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")

fun aMorse(texto: String): String =
    normalizar(texto).split(" ").joinToString(" / ") { palabra ->
        palabra.mapNotNull { MORSE[it] }.joinToString(" ")
    }

// ---------- 2. Emisor por linterna ----------
class MorseTorch(context: Context, private val unidadMs: Long = 200L) {
    private val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val cameraId = cm.cameraIdList.firstOrNull { id ->
        cm.getCameraCharacteristics(id)
            .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }

    val disponible get() = cameraId != null

    private fun luz(on: Boolean) {
        cameraId?.let { runCatching { cm.setTorchMode(it, on) } }
    }

    // Reglas Morse: punto = 1u, raya = 3u, entre símbolos = 1u,
    // entre letras = 3u, entre palabras = 7u
    suspend fun enviar(texto: String) {
        val palabras = normalizar(texto).split(" ")
        try {
            palabras.forEachIndexed { i, palabra ->
                palabra.forEachIndexed { j, letra ->
                    val codigo = MORSE[letra] ?: return@forEachIndexed
                    codigo.forEachIndexed { k, simbolo ->
                        luz(true)
                        delay(if (simbolo == '.') unidadMs else unidadMs * 3)
                        luz(false)
                        if (k < codigo.length - 1) delay(unidadMs)
                    }
                    if (j < palabra.length - 1) delay(unidadMs * 3)
                }
                if (i < palabras.size - 1) delay(unidadMs * 7)
            }
        } finally {
            luz(false) // siempre apagar, incluso si se cancela
        }
    }
}

// ---------- 3. Modelo del chat ----------
data class Mensaje(val texto: String, val morse: String)

// ---------- 4. UI ----------
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ChatMorse() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatMorse() {
    val context = LocalContext.current
    val torch = remember { MorseTorch(context) }
    val mensajes = remember { mutableStateListOf<Mensaje>() }
    var entrada by remember { mutableStateOf("") }
    var enviando by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Morse Chat") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF075E54),
                    titleContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Color(0xFFECE5DD))
        ) {
            if (!torch.disponible) {
                Text(
                    "Este dispositivo no tiene flash/linterna.",
                    Modifier.padding(12.dp), color = Color.Red
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(mensajes) { m ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Column(
                            Modifier
                                .widthIn(max = 280.dp)
                                .background(Color(0xFFDCF8C6), RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            Text(m.texto)
                            Text(m.morse, style = MaterialTheme.typography.bodySmall,
                                color = Color.DarkGray)
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = entrada,
                    onValueChange = { entrada = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Escribe un mensaje") },
                    shape = RoundedCornerShape(24.dp),
                    enabled = !enviando
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = entrada.isNotBlank() && !enviando && torch.disponible,
                    onClick = {
                        val texto = entrada.trim()
                        entrada = ""
                        mensajes.add(Mensaje(texto, aMorse(texto)))
                        scope.launch {
                            listState.animateScrollToItem(mensajes.lastIndex)
                            enviando = true
                            torch.enviar(texto)
                            enviando = false
                        }
                    }
                ) { Text(if (enviando) "…" else "Enviar") }
            }
        }
    }
}
