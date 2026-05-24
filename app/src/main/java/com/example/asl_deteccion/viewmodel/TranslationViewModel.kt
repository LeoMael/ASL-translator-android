package com.example.asl_deteccion.viewmodel

import android.app.Application
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.asl_deteccion.classifier.ASLClassifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.ArrayDeque

class TranslationViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {
    
    private val classifier = ASLClassifier(application)
    
    // Estados de UI observables por Compose
    private val _currentText = mutableStateOf("")
    val currentText: State<String> = _currentText

    private val _wordBuffer = mutableStateOf("")
    val wordBuffer: State<String> = _wordBuffer

    private val _currentLetter = mutableStateOf("-")
    val currentLetter: State<String> = _currentLetter

    private val _currentConfidence = mutableStateOf(0f)
    val currentConfidence: State<Float> = _currentConfidence

    private val _wordsPerMinute = mutableStateOf(0)
    val wordsPerMinute: State<Int> = _wordsPerMinute

    private val _totalWords = mutableStateOf(0)
    val totalWords: State<Int> = _totalWords

    private val _elapsedTimeStr = mutableStateOf("0:00")
    val elapsedTimeStr: State<String> = _elapsedTimeStr

    private val _accuracyPercentage = mutableStateOf(0)
    val accuracyPercentage: State<Int> = _accuracyPercentage

    private val _topLetters = mutableStateOf<List<Pair<String, Int>>>(emptyList())
    val topLetters: State<List<Pair<String, Int>>> = _topLetters

    private val _deleteMode = mutableStateOf("none")
    val deleteMode: State<String> = _deleteMode

    private val _sensitivity = mutableStateOf(0.75f)
    val sensitivity: State<Float> = _sensitivity

    private val _detectionSpeed = mutableStateOf(0.4f)
    val detectionSpeed: State<Float> = _detectionSpeed

    private val _isCameraActive = mutableStateOf(false)
    val isCameraActive: State<Boolean> = _isCameraActive

    private val _isFrontCamera = mutableStateOf(true)
    val isFrontCamera: State<Boolean> = _isFrontCamera

    private val _currentTip = mutableStateOf("")
    val currentTip: State<String> = _currentTip

    // Variables internas de traducción
    private val predictionBuffer = ArrayDeque<String>(25) // Aumentado de 10 a 25 para ralentizar la velocidad de confirmación y estabilizar la escritura
    private var lastPrediction = ""
    private var lastPredictionTime = 0L

    private var isDeleting = false
    private var deleteStartTime = 0L
    private var lastDeleteActionTime = 0L
    
    private var sessionStartTime = System.currentTimeMillis()
    private val letterCounts = mutableMapOf<String, Int>()

    private var statsJob: Job? = null
    private var tipsJob: Job? = null

    // Historial de un nivel para la funcionalidad de Deshacer (Undo)
    private var lastTextState = ""
    private var lastWordBufferState = ""

    private fun saveStateForUndo() {
        lastTextState = _currentText.value
        lastWordBufferState = _wordBuffer.value
    }

    // TTS
    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    init {
        tts = TextToSpeech(application, this)
        startStatsTracker()
        startTipsRotator()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.let {
                val result = it.setLanguage(Locale.getDefault())
                if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                    isTtsReady = true
                }
            }
        }
    }

    fun toggleCamera() {
        _isCameraActive.value = !_isCameraActive.value
        if (_isCameraActive.value) {
            // Reiniciar sesión si se vuelve a encender la cámara
            sessionStartTime = System.currentTimeMillis()
            _totalWords.value = 0
            _wordsPerMinute.value = 0
            letterCounts.clear()
            _topLetters.value = emptyList()
        }
    }

    fun toggleCameraLens() {
        _isFrontCamera.value = !_isFrontCamera.value
    }

    fun setCameraActive(active: Boolean) {
        _isCameraActive.value = active
    }

    fun updateSensitivity(value: Float) {
        _sensitivity.value = value
    }

    fun updateDetectionSpeed(value: Float) {
        _detectionSpeed.value = value
    }

    fun processLandmarks(landmarks: FloatArray) {
        val result = classifier.predict(landmarks)
        val predictedLetter = result.label
        val confidence = result.confidence

        _currentLetter.value = predictedLetter
        _currentConfidence.value = confidence

        if (confidence > _sensitivity.value) {
            synchronized(predictionBuffer) {
                if (predictionBuffer.size >= 25) { // Aumentado de 10 a 25
                    predictionBuffer.pollFirst()
                }
                predictionBuffer.addLast(predictedLetter)
            }

            val bufferList = synchronized(predictionBuffer) { predictionBuffer.toList() }
            val mostCommon = bufferList.groupBy { it }.maxByOrNull { it.value.size }?.key ?: ""
            val countMostCommon = bufferList.count { it == mostCommon }
            val consistency = countMostCommon.toFloat() / bufferList.size

            // Requiere que haya al menos 15 muestras en el búfer y un 80% de estabilidad en los fotogramas detectados.
            // A 30 fps, esto requiere mantener la seña estable durante ~650-800 ms.
            if (bufferList.size >= 15 && consistency > 0.8f) {
                val currentTime = System.currentTimeMillis()

                if (mostCommon == "DELETE") {
                    handleDeleteGesture(currentTime)
                } else {
                    resetDeleteState()

                    val cooldownMs = (_detectionSpeed.value * 1000).toLong()
                    if (mostCommon != lastPrediction && (currentTime - lastPredictionTime) > cooldownMs) {
                        if (mostCommon == "SPACE") {
                            addSpace()
                        } else {
                            addCharacter(mostCommon)
                        }
                        lastPrediction = mostCommon
                        lastPredictionTime = currentTime
                        updateLetterStats(mostCommon)
                    }
                }
            }
        } else {
            resetDeleteState()
        }
    }

    private fun handleDeleteGesture(currentTime: Long) {
        if (!isDeleting) {
            isDeleting = true
            deleteStartTime = currentTime
            _deleteMode.value = "char"
            
            // Borrar el primer carácter inmediatamente al iniciar el gesto
            deleteLastChar()
            lastDeleteActionTime = currentTime
        } else {
            val duration = (currentTime - deleteStartTime) / 1000f
            if (duration < 2.5f) {
                _deleteMode.value = "char"
                
                // Retraso inicial de 1.2 segundos para el segundo carácter (evita borrar de más por accidente)
                // y luego borrar de forma continua cada 500 ms.
                val elapsedSinceLastDelete = currentTime - lastDeleteActionTime
                val isWaitingForSecondChar = duration < 1.2f
                val repeatInterval = if (isWaitingForSecondChar) 1200 else 500
                
                if (elapsedSinceLastDelete > repeatInterval) {
                    deleteLastChar()
                    lastDeleteActionTime = currentTime
                }
            } else if (duration < 5.5f) {
                _deleteMode.value = "word"
                if (currentTime - lastDeleteActionTime > 1000) { // Borrar una palabra cada 1000 ms
                    deleteLastWord()
                    lastDeleteActionTime = currentTime
                }
            } else {
                _deleteMode.value = "all"
                clearTextInternal()
                resetDeleteState()
            }
        }
    }

    private fun resetDeleteState() {
        if (isDeleting) {
            isDeleting = false
            deleteStartTime = 0L
            _deleteMode.value = "none"
        }
    }

    fun onHandLost() {
        resetDeleteState()
        _currentLetter.value = "-"
        _currentConfidence.value = 0f
        lastPrediction = ""
        synchronized(predictionBuffer) {
            predictionBuffer.clear()
        }
    }

    fun addSpace() {
        saveStateForUndo()
        _currentText.value += " "
        speak(_wordBuffer.value)
        _wordBuffer.value = ""
        _totalWords.value += 1
        updateWPM()
    }

    fun addCharacter(char: String) {
        saveStateForUndo()
        _currentText.value += char
        _wordBuffer.value += char
    }

    fun deleteLastChar() {
        saveStateForUndo()
        val text = _currentText.value
        if (text.isNotEmpty()) {
            _currentText.value = text.dropLast(1)
            val word = _wordBuffer.value
            if (word.isNotEmpty()) {
                _wordBuffer.value = word.dropLast(1)
            }
        }
    }

    fun deleteLastWord() {
        saveStateForUndo()
        val text = _currentText.value.trimEnd()
        val lastSpace = text.lastIndexOf(' ')
        if (lastSpace != -1) {
            _currentText.value = text.substring(0, lastSpace + 1)
        } else {
            _currentText.value = ""
        }
        _wordBuffer.value = ""
    }

    fun clearText() {
        saveStateForUndo()
        clearTextInternal()
    }

    private fun clearTextInternal() {
        _currentText.value = ""
        _wordBuffer.value = ""
    }

    fun undoLast() {
        val tempText = _currentText.value
        val tempWord = _wordBuffer.value
        
        _currentText.value = lastTextState
        _wordBuffer.value = lastWordBufferState
        
        lastTextState = tempText
        lastWordBufferState = tempWord
    }

    fun resetAll() {
        saveStateForUndo()
        _sensitivity.value = 0.75f
        _detectionSpeed.value = 0.4f
        clearTextInternal()
        
        sessionStartTime = System.currentTimeMillis()
        _totalWords.value = 0
        _wordsPerMinute.value = 0
        _elapsedTimeStr.value = "0:00"
        _accuracyPercentage.value = 0
        letterCounts.clear()
        _topLetters.value = emptyList()
        
        lastPrediction = ""
        synchronized(predictionBuffer) {
            predictionBuffer.clear()
        }
    }

    fun speakText() {
        speak(_currentText.value)
    }

    private fun speak(text: String) {
        if (isTtsReady && text.isNotBlank()) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
        }
    }

    private fun updateWPM() {
        val elapsedMinutes = (System.currentTimeMillis() - sessionStartTime) / 60000f
        if (elapsedMinutes > 0f) {
            _wordsPerMinute.value = (_totalWords.value / elapsedMinutes).toInt()
        }
    }

    private fun updateLetterStats(letter: String) {
        if (letter == "SPACE" || letter == "DELETE") return
        val count = letterCounts.getOrDefault(letter, 0) + 1
        letterCounts[letter] = count
        
        _topLetters.value = letterCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { Pair(it.key, it.value) }
    }

    private fun startStatsTracker() {
        statsJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                if (_isCameraActive.value) {
                    val elapsed = System.currentTimeMillis() - sessionStartTime
                    val mins = (elapsed / 60000).toInt()
                    val secs = ((elapsed % 60000) / 1000).toInt()
                    _elapsedTimeStr.value = String.format("%d:%02d", mins, secs)
                    
                    updateWPM()
                    
                    synchronized(predictionBuffer) {
                        if (predictionBuffer.isNotEmpty()) {
                            val bufferList = predictionBuffer.toList()
                            val uniqueCount = bufferList.distinct().size
                            val consistency = 1f - (uniqueCount.toFloat() / bufferList.size)
                            _accuracyPercentage.value = (consistency * 100).toInt().coerceIn(0, 100)
                        }
                    }
                }
            }
        }
    }

    private fun startTipsRotator() {
        val tips = listOf(
            "Mantén la mano estable para mejor detección",
            "Usa buena iluminación para resultados óptimos",
            "Mantén presionado DELETE para borrar palabras",
            "La práctica mejora la velocidad de traducción",
            "Ajusta la sensibilidad si hay muchos errores"
        )
        tipsJob = viewModelScope.launch {
            var index = 0
            while (true) {
                _currentTip.value = "Tip: ${tips[index]}"
                delay(5000)
                index = (index + 1) % tips.size
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        statsJob?.cancel()
        tipsJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        classifier.close()
    }
}
