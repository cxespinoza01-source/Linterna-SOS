package com.example.linternasos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val morse = mapOf(
    'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
    'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
    'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
    'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
    'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
    'Z' to "--..", '0' to "-----", '1' to ".----", '2' to "..---",
    '3' to "...--", '4' to "....-", '5' to ".....", '6' to "-....",
    '7' to "--...", '8' to "---..", '9' to "----."
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 10)
        }
        setContent { MaterialTheme { LinternaApp(this) } }
    }
}

@Composable
private fun LinternaApp(context: Context) {
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Linterna SOS", style = MaterialTheme.typography.headlineMedium)
        Text("Escribe un mensaje y transmítelo con destellos en código Morse.")
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(history) { item -> Text(item, Modifier.fillMaxWidth().padding(8.dp)) }
        }
        OutlinedTextField(
            value = message,
            onValueChange = { message = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Escribe un mensaje") },
            enabled = !sending
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val text = message.trim()
                if (text.isNotEmpty()) {
                    history.add("Tú: $text")
                    message = ""
                    sending = true
                    scope.launch {
                        try { transmit(context, text) }
                        finally { sending = false }
                    }
                }
            },
            enabled = message.isNotBlank() && !sending,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (sending) "Transmitiendo..." else "Enviar con linterna") }
    }
}

private suspend fun transmit(context: Context, text: String) {
    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = manager.cameraIdList.firstOrNull { cameraId ->
        manager.getCameraCharacteristics(cameraId)
            .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    } ?: return
    suspend fun flash(on: Boolean) { manager.setTorchMode(id, on) }
    try {
        text.uppercase().split(" ").forEachIndexed { wordIndex, word ->
            word.forEachIndexed { letterIndex, char ->
                val code = morse[char]
                if (code != null) {
                    code.forEachIndexed { symbolIndex, symbol ->
                        flash(true)
                        delay(if (symbol == '.') 200 else 600)
                        flash(false)
                        if (symbolIndex < code.lastIndex) delay(200)
                    }
                    if (letterIndex < word.lastIndex) delay(600)
                }
            }
            if (wordIndex < text.split(" ").lastIndex) delay(1400)
        }
    } finally { flash(false) }
}
