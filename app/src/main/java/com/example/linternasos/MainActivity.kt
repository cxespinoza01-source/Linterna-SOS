package com.example.linternasos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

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
private val reverseMorse = morse.entries.associate { it.value to it.key }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { LinternaApp(this) } }
    }
}

@Composable
private fun LinternaApp(context: Context) {
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var received by remember { mutableStateOf("") }
    val history = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    var hasCamera by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamera = granted
        if (granted) reading = true
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Linterna SOS", style = MaterialTheme.typography.headlineMedium)
        Text("Envía mensajes con destellos o recibe código Morse usando la cámara.")
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { reading = false }, enabled = !sending, modifier = Modifier.weight(1f)) { Text("Enviar") }
            Button(onClick = { if (hasCamera) reading = true else cameraPermission.launch(Manifest.permission.CAMERA) }, enabled = !sending, modifier = Modifier.weight(1f)) { Text("Leer con cámara") }
        }
        if (reading) {
            Spacer(Modifier.height(10.dp))
            Text("Apunta la cámara hacia la linterna que transmite. Mantén el destello dentro del recuadro.")
            if (hasCamera) {
                CameraMorseReader(
                    context = context,
                    onMessage = { decoded -> received = decoded }
                )
            } else {
                Text("Permite el acceso a la cámara y vuelve a abrir esta opción.")
            }
            Spacer(Modifier.height(8.dp))
            Text("Mensaje recibido:", style = MaterialTheme.typography.titleMedium)
            Text(if (received.isBlank()) "Esperando destellos..." else received, style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { received = "" }) { Text("Borrar") }
                Button(onClick = { if (received.isNotBlank()) { history.add("Recibido: $received"); received = "" } }) { Text("Guardar") }
            }
        } else {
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
}

@Composable
private fun CameraMorseReader(context: Context, onMessage: (String) -> Unit) {
    val previewView = remember { PreviewView(context) }
    val analyzer = remember { MorseFlashAnalyzer(onMessage) }
    DisposableEffect(previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = Executors.newSingleThreadExecutor()
        val listener = Runnable {
            try {
                val provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor, analyzer)
                provider.unbindAll()
                provider.bindToLifecycle(context as LifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (_: Exception) { }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            try { cameraProviderFuture.get().unbindAll() } catch (_: Exception) { }
            executor.shutdown()
        }
    }
    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxWidth().height(230.dp)
    )
}

private class MorseFlashAnalyzer(private val onMessage: (String) -> Unit) : ImageAnalysis.Analyzer {
    private var signalOn = false
    private var signalStarted = 0L
    private var silenceStarted = 0L
    private var symbols = StringBuilder()
    private var decoded = StringBuilder()
    private var lastPublished = ""

    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val width = image.width
            val height = image.height
            val left = width * 35 / 100
            val right = width * 65 / 100
            val top = height * 35 / 100
            val bottom = height * 65 / 100
            var total = 0L
            var count = 0
            var y = top
            while (y < bottom) {
                var x = left
                while (x < right) {
                    val index = y * plane.rowStride + x * plane.pixelStride
                    if (index < buffer.limit()) {
                        total += buffer.get(index).toInt() and 0xff
                        count++
                    }
                    x += 4
                }
                y += 4
            }
            val bright = count > 0 && total / count > 175
            val now = SystemClock.elapsedRealtime()
            if (bright && !signalOn) {
                if (silenceStarted > 0) finishSilence(now - silenceStarted)
                signalOn = true
                signalStarted = now
            } else if (!bright && signalOn) {
                val duration = now - signalStarted
                symbols.append(if (duration < 380) '.' else '-')
                signalOn = false
                silenceStarted = now
            } else if (!bright && !signalOn && silenceStarted > 0) {
                val gap = now - silenceStarted
                if (gap >= 500 && symbols.isNotEmpty()) {
                    decodeLetter()
                    silenceStarted = now
                }
                if (gap >= 1250 && decoded.isNotEmpty() && decoded.last() != ' ') {
                    decoded.append(' ')
                    publish()
                }
            }
        } catch (_: Exception) {
        } finally {
            image.close()
        }
    }

    private fun finishSilence(gap: Long) {
        if (gap >= 500 && symbols.isNotEmpty()) decodeLetter()
        if (gap >= 1250 && decoded.isNotEmpty() && decoded.last() != ' ') decoded.append(' ')
        publish()
    }

    private fun decodeLetter() {
        val letter = reverseMorse[symbols.toString()]
        if (letter != null) decoded.append(letter)
        symbols = StringBuilder()
        publish()
    }

    private fun publish() {
        val value = decoded.toString().trimEnd()
        if (value != lastPublished && value.isNotEmpty()) {
            lastPublished = value
            onMessage(value)
        }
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
