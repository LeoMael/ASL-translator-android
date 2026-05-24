package com.example.asl_deteccion.ui

import android.widget.Toast
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.asl_deteccion.landmarker.HandLandmarkerHelper
import com.example.asl_deteccion.viewmodel.TranslationViewModel
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.Executors

// Paleta de Colores Premium
val DarkBg = Color(0xFF0F172A)      // Azul pizarra muy oscuro
val SurfaceBg = Color(0x15FFFFFF)   // Fondo translúcido (Glassmorphism)
val BorderColor = Color(0x22FFFFFF) // Borde translúcido
val NeonTeal = Color(0xFF00F2FE)    // Cian brillante neón
val NeonPurple = Color(0xFF4FACFE)  // Azul violeta neón
val ActiveGreen = Color(0xFF10B981) // Verde esmeralda neón
val AlertRed = Color(0xFFEF4444)    // Rojo brillante
val TextPrimary = Color(0xFFF8FAFC) // Blanco suave
val TextSecondary = Color(0xFF94A3B8)// Gris azulado suave

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ASLAppScreen(viewModel: TranslationViewModel) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var showSettings by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Mantener la pantalla encendida para evitar que el celular se suspenda al usar la app
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DarkBg, Color(0xFF030712))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header integrado y ultra-compacto
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "ASL Translator",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (viewModel.isCameraActive.value) ActiveGreen else AlertRed)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Botón de Guía (Abre la modal con la imagen del alfabeto)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x1AFFFFFF))
                            .border(1.dp, BorderColor, RoundedCornerShape(6.dp))
                            .clickable { showGuide = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Guía",
                            color = NeonTeal,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Botón de Ajustes (Abre la ventana modal)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x1AFFFFFF))
                            .border(1.dp, BorderColor, RoundedCornerShape(6.dp))
                            .clickable { showSettings = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Ajustes",
                            color = NeonTeal,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Contenido de la pantalla principal (Traducción permanente)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                TranslatorTabContent(viewModel, clipboardManager, context)
            }
        }

        // Ventana Modal de Guía (Dialog interactivo con zoom de la imagen de señas)
        if (showGuide) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showGuide = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .fillMaxHeight(0.85f)
                        .border(1.dp, BorderColor, RoundedCornerShape(16.dp)),
                    colors = CardDefaults.cardColors(containerColor = DarkBg),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Guía del Alfabeto ASL",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x1AEF4444))
                                    .border(1.dp, AlertRed, RoundedCornerShape(6.dp))
                                    .clickable { showGuide = false }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Cerrar",
                                    color = AlertRed,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // WebView para renderizar y hacer zoom sobre la imagen local
                        AndroidView(
                            factory = { ctx ->
                                android.webkit.WebView(ctx).apply {
                                    settings.apply {
                                        javaScriptEnabled = true
                                        supportZoom()
                                        builtInZoomControls = true
                                        displayZoomControls = false
                                        useWideViewPort = true
                                        loadWithOverviewMode = true
                                        allowFileAccess = true // Habilitar acceso a archivos de assets locales
                                    }
                                    webViewClient = android.webkit.WebViewClient()
                                    loadUrl("file:///android_asset/asl_alphabet.jpg")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, BorderColor, RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
        }

        // Ventana Modal de Ajustes (Bottom Sheet deslizante)
        if (showSettings) {
            ModalBottomSheet(
                onDismissRequest = { showSettings = false },
                sheetState = sheetState,
                containerColor = DarkBg,
                scrimColor = Color.Black.copy(alpha = 0.7f),
                dragHandle = { BottomSheetDefaults.DragHandle(color = BorderColor) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.85f)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    SettingsTabContent(viewModel)
                }
            }
        }
    }
}

@Composable
fun TranslatorTabContent(
    viewModel: TranslationViewModel,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager,
    context: android.content.Context
) {
    var latestLandmarks by remember { mutableStateOf<HandLandmarkerResult?>(null) }
    var latestRotation by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Vista de la cámara frontal con su overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(16.dp))
                .background(Color.Black)
        ) {
            if (viewModel.isCameraActive.value) {
                CameraPreview(
                    viewModel = viewModel,
                    onResultsUpdated = { results, rotation ->
                        latestLandmarks = results
                        latestRotation = rotation
                    }
                )
                latestLandmarks?.let { landmarkerResult ->
                    HandLandmarksOverlay(
                        result = landmarkerResult,
                        rotation = latestRotation,
                        isFrontCamera = viewModel.isFrontCamera.value
                    )
                }

                // Botón de Girar Cámara (esquina superior derecha)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x88000000))
                        .border(1.dp, BorderColor, RoundedCornerShape(6.dp))
                        .clickable { viewModel.toggleCameraLens() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Girar",
                        color = NeonTeal,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Cámara Inactiva",
                        color = TextSecondary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { viewModel.toggleCamera() },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonPurple),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Iniciar Traductor", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Fila horizontal para Letra Detectada y Cuadro de Traducción
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Panel Letra Actual
            Card(
                modifier = Modifier
                    .weight(0.7f)
                    .fillMaxHeight(),
                colors = CardDefaults.cardColors(containerColor = SurfaceBg),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = viewModel.currentLetter.value,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        color = NeonTeal
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val confidence = viewModel.currentConfidence.value
                    LinearProgressIndicator(
                        progress = confidence,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape),
                        color = NeonTeal,
                        trackColor = Color(0x22FFFFFF)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${(confidence * 100).toInt()}%",
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                }
            }

            // Panel de Traducción
            Card(
                modifier = Modifier
                    .weight(1.3f)
                    .fillMaxHeight(),
                colors = CardDefaults.cardColors(containerColor = SurfaceBg),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Traducción",
                        color = NeonTeal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 4.dp)
                            .background(Color(0x22000000), RoundedCornerShape(8.dp))
                            .border(1.dp, BorderColor, RoundedCornerShape(8.dp))
                            .padding(6.dp)
                    ) {
                        val text = viewModel.currentText.value
                        Text(
                            text = text.ifEmpty { "Señas..." },
                            color = if (text.isEmpty()) TextSecondary else TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(viewModel.currentText.value))
                                Toast.makeText(context, "Texto copiado", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FFFFFF)),
                            contentPadding = PaddingValues(0.dp),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("Copiar", color = TextPrimary, fontSize = 11.sp)
                        }

                        Button(
                            onClick = { viewModel.speakText() },
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FFFFFF)),
                            contentPadding = PaddingValues(0.dp),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("Escuchar", color = TextPrimary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Indicador de borrado inteligente activo
        AnimatedVisibility(visible = viewModel.deleteMode.value != "none") {
            val color = when (viewModel.deleteMode.value) {
                "all" -> AlertRed
                "word" -> Color(0xFFF59E0B)
                else -> NeonTeal
            }
            val textDelete = when (viewModel.deleteMode.value) {
                "all" -> "¡BORRANDO TODO!"
                "word" -> "Borrando palabras..."
                else -> "Borrando caracteres..."
            }
            Text(
                text = textDelete,
                color = color,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }

        // Botones de Edición Rápida
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QuickEditButton(text = "Espacio", Modifier.weight(1f)) {
                viewModel.addSpace()
            }
            QuickEditButton(text = "Borrar", Modifier.weight(1f)) {
                viewModel.deleteLastChar()
            }
            QuickEditButton(text = "Limpiar", Modifier.weight(1f), isAlert = true) {
                viewModel.clearText()
            }
            QuickEditButton(text = "Deshacer", Modifier.weight(1f)) {
                viewModel.undoLast()
            }
        }

        // Botón Detener Cámara si está activa
        if (viewModel.isCameraActive.value) {
            Button(
                onClick = { viewModel.toggleCamera() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "Detener Traductor",
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun SettingsTabContent(viewModel: TranslationViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Ajustes de Sensibilidad y Velocidad
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SurfaceBg),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderColor)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Parámetros de Detección",
                    color = NeonTeal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )

                Column {
                    Text(
                        text = "Sensibilidad: ${(viewModel.sensitivity.value * 100).toInt()}%",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = viewModel.sensitivity.value,
                        onValueChange = { viewModel.updateSensitivity(it) },
                        valueRange = 0.5f..0.95f,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonTeal,
                            activeTrackColor = NeonTeal
                        )
                    )
                }

                Column {
                    Text(
                        text = "Velocidad de Escritura: ${String.format("%.1f", viewModel.detectionSpeed.value)}s",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = viewModel.detectionSpeed.value,
                        onValueChange = { viewModel.updateDetectionSpeed(it) },
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonTeal,
                            activeTrackColor = NeonTeal
                        )
                    )
                }
            }
        }

        // Botón de Reiniciar Todo
        Button(
            onClick = { viewModel.resetAll() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = "Reiniciar Todo",
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontSize = 14.sp
            )
        }

        // Panel de Métricas/Estadísticas
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SurfaceBg),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderColor)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Métricas de Sesión",
                    color = NeonTeal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth().height(70.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricCard(icon = "", title = "PPM", value = viewModel.wordsPerMinute.value.toString(), modifier = Modifier.weight(1f))
                    MetricCard(icon = "", title = "Palabras", value = viewModel.totalWords.value.toString(), modifier = Modifier.weight(1f))
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(70.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricCard(icon = "", title = "Tiempo", value = viewModel.elapsedTimeStr.value, modifier = Modifier.weight(1f))
                    MetricCard(icon = "", title = "Precisión", value = "${viewModel.accuracyPercentage.value}%", modifier = Modifier.weight(1f))
                }
            }
        }

        // Gráfico de Frecuencias de Letras Usadas
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SurfaceBg),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BorderColor)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Letras Más Detectadas",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )

                val topLetters = viewModel.topLetters.value
                if (topLetters.isEmpty()) {
                    Text(
                        text = "No hay datos de letras detectadas aún.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    val maxCount = topLetters.maxOf { it.second }.toFloat()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        topLetters.forEach { (letter, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = letter,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.width(20.dp)
                                )
                                val progress = if (maxCount > 0) count / maxCount else 0f
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(12.dp)
                                        .background(Color(0x11FFFFFF), CircleShape)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(progress)
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(NeonPurple, NeonTeal)
                                                ),
                                                CircleShape
                                            )
                                    )
                                }
                                Text(
                                    text = count.toString(),
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.width(24.dp),
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                }
            }
        }

        // Consejos Rotativos y Versión
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = viewModel.currentTip.value,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "v2.1 Professional Edition (Android)",
                    color = BorderColor,
                    fontSize = 9.sp
                )
            }
        }
    }
}



@Composable
fun QuickEditButton(
    text: String,
    modifier: Modifier = Modifier,
    isAlert: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .background(
                if (isAlert) Color(0x1AEF4444) else Color(0x1AFFFFFF),
                RoundedCornerShape(8.dp)
            )
            .border(
                1.dp,
                if (isAlert) AlertRed else BorderColor,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (isAlert) AlertRed else TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun MetricCard(
    icon: String,
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxSize(),
        colors = CardDefaults.cardColors(containerColor = SurfaceBg),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (icon.isNotEmpty()) {
                Text(text = icon, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(2.dp))
            }
            Text(
                text = value,
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                color = TextSecondary,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun CameraPreview(
    viewModel: TranslationViewModel,
    onResultsUpdated: (HandLandmarkerResult?, Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    
    // Registrar el estado para recomposición al cambiar de cámara
    val isFrontCamera = viewModel.isFrontCamera.value
    
    // Executor para correr MediaPipe en hilo separado
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    val helper = remember {
        HandLandmarkerHelper(
            context = context,
            minHandDetectionConfidence = 0.5f,
            landmarkerListener = object : HandLandmarkerHelper.LandmarkerListener {
                override fun onError(error: String) {
                    Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                }

                override fun onResults(result: HandLandmarkerResult, mpImage: MPImage, rotation: Int) {
                    onResultsUpdated(result, rotation)
                    
                    val landmarksList = result.landmarks()
                    if (landmarksList.isNotEmpty()) {
                        val handLandmarks = landmarksList[0]
                        if (handLandmarks.size == 21) {
                            // Obtener dimensiones del frame rotado (upright)
                            val isSwapped = rotation == 90 || rotation == 270
                            val frameW = if (isSwapped) mpImage.height else mpImage.width
                            val frameH = if (isSwapped) mpImage.width else mpImage.height
                            
                            // Si la cámara está en Portrait, el alto (H) es la dimensión larga (e.g. 640 en vez de 480).
                            // Escalamos X a 0.75 y Y a 1.3333 para normalizarlos perfectamente a la escala Landscape 4:3 de Python.
                            val isPortrait = frameH > frameW
                            val scaleX = if (isPortrait) 0.75f else 1.0f
                            val scaleY = if (isPortrait) 1.3333f else 1.0f
                            val scaleZ = scaleX

                            // Rotar muñeca (origen)
                            val wrist = handLandmarks[0]
                            val (wristX, wristY) = when (rotation) {
                                90 -> Pair(1f - wrist.y(), wrist.x())
                                180 -> Pair(1f - wrist.x(), 1f - wrist.y())
                                270 -> Pair(wrist.y(), 1f - wrist.x())
                                else -> Pair(wrist.x(), wrist.y())
                            }
                            val wristZ = wrist.z()

                            val extracted = FloatArray(63)
                            for (i in 0 until 21) {
                                val lm = handLandmarks[i]
                                // Rotar cada landmark para alinearlo verticalmente
                                val (lmX, lmY) = when (rotation) {
                                    90 -> Pair(1f - lm.y(), lm.x())
                                    180 -> Pair(1f - lm.x(), 1f - lm.y())
                                    270 -> Pair(lm.y(), 1f - lm.x())
                                    else -> Pair(lm.x(), lm.y())
                                }
                                val lmZ = lm.z()

                                // En ambas cámaras (frontal y trasera) medimos la diferencia relativa X respecto a la muñeca
                                // de forma idéntica, ya que el clasificador se basa en la orientación de frente de la mano.
                                extracted[i * 3] = (wristX - lmX) * scaleX
                                extracted[i * 3 + 1] = (lmY - wristY) * scaleY
                                extracted[i * 3 + 2] = (lmZ - wristZ) * scaleZ
                            }
                            viewModel.processLandmarks(extracted)
                        }
                    } else {
                        onResultsUpdated(null, rotation)
                        viewModel.onHandLost()
                    }
                }
            }
        )
    }

    // El cambio de sensibilidad del clasificador se evalúa dinámicamente en el ViewModel,
    // por lo que no es necesario reiniciar el motor de MediaPipe (evitando bloqueos o nativas).

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize()
    ) { view ->
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            // Preview
            val preview = Preview.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .build().also {
                    it.setSurfaceProvider(view.surfaceProvider)
                }

            // Image Analysis
            val imageAnalyzer = ImageAnalysis.Builder()
                .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()

            imageAnalyzer.setAnalyzer(cameraExecutor) { imageProxy ->
                try {
                    if (viewModel.isCameraActive.value) {
                        helper.detectLiveStream(imageProxy)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    imageProxy.close()
                }
            }

            // Selector de cámara basado en el estado reactivo
            val cameraSelector = if (isFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            try {
                // Unbind todo antes de volver a enlazar
                cameraProvider.unbindAll()

                // Bind a ciclo de vida
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    imageAnalyzer
                )
            } catch (exc: Exception) {
                exc.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
            helper.clearHandLandmarker()
        }
    }
}

@Composable
fun HandLandmarksOverlay(result: HandLandmarkerResult, rotation: Int, isFrontCamera: Boolean) {
    // Definimos las conexiones oficiales de la mano de MediaPipe
    val connections = remember {
        listOf(
            // Pulgar
            Pair(0, 1), Pair(1, 2), Pair(2, 3), Pair(3, 4),
            // Índice
            Pair(0, 5), Pair(5, 6), Pair(6, 7), Pair(7, 8),
            // Medio
            Pair(9, 10), Pair(10, 11), Pair(11, 12),
            // Anular
            Pair(13, 14), Pair(14, 15), Pair(15, 16),
            // Meñique
            Pair(0, 17), Pair(17, 18), Pair(18, 19), Pair(19, 20),
            // Nudillos que unen la palma
            Pair(5, 9), Pair(9, 13), Pair(13, 17)
        )
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height

        result.landmarks().forEach { handLandmarks ->
            // 1. Dibujar líneas de conexión en verde neón brillante
            connections.forEach { (startIdx, endIdx) ->
                if (startIdx < handLandmarks.size && endIdx < handLandmarks.size) {
                    val startLm = handLandmarks[startIdx]
                    val endLm = handLandmarks[endIdx]

                    // Rotar puntos al espacio upright
                    val (sRotX, sRotY) = when (rotation) {
                        90 -> Pair(1f - startLm.y(), startLm.x())
                        180 -> Pair(1f - startLm.x(), 1f - startLm.y())
                        270 -> Pair(startLm.y(), 1f - startLm.x())
                        else -> Pair(startLm.x(), startLm.y())
                    }
                    val (eRotX, eRotY) = when (rotation) {
                        90 -> Pair(1f - endLm.y(), endLm.x())
                        180 -> Pair(1f - endLm.x(), 1f - endLm.y())
                        270 -> Pair(endLm.y(), 1f - endLm.x())
                        else -> Pair(endLm.x(), endLm.y())
                    }

                    // En cámara frontal espejamos el eje X para coincidir visualmente.
                    // En cámara trasera usamos la orientación física directa.
                    val startX = if (isFrontCamera) 1f - sRotX else sRotX
                    val endX = if (isFrontCamera) 1f - eRotX else eRotX
                    val startPoint = Offset(startX * width, sRotY * height)
                    val endPoint = Offset(endX * width, eRotY * height)

                    drawLine(
                        color = Color(0xFF00FFCC),
                        start = startPoint,
                        end = endPoint,
                        strokeWidth = 3.dp.toPx()
                    )
                }
            }

            // 2. Dibujar círculos en las articulaciones
            handLandmarks.forEachIndexed { index, landmark ->
                // Rotar punto al espacio upright
                val (rotX, rotY) = when (rotation) {
                    90 -> Pair(1f - landmark.y(), landmark.x())
                    180 -> Pair(1f - landmark.x(), 1f - landmark.y())
                    270 -> Pair(landmark.y(), 1f - landmark.x())
                    else -> Pair(landmark.x(), landmark.y())
                }

                val finalX = if (isFrontCamera) 1f - rotX else rotX
                val point = Offset(finalX * width, rotY * height)
                
                // Puntas de los dedos en azul neón, resto en rosa neón
                val isFingertip = index in listOf(4, 8, 12, 16, 20)
                val dotColor = if (isFingertip) Color(0xFF00E5FF) else Color(0xFFFF2D55)
                val radius = if (isFingertip) 6.dp.toPx() else 4.dp.toPx()

                drawCircle(
                    color = dotColor,
                    radius = radius,
                    center = point
                )
            }
        }
    }
}
