package com.example.asl_deteccion.classifier

import android.content.Context
import org.json.JSONArray
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import java.io.IOException

class ASLClassifier(private val context: Context) {
    private var model: CompiledModel? = null
    private var labels: List<String> = emptyList()
    private var isModelLoaded = false
    private var inputBuffers: List<TensorBuffer>? = null
    private var outputBuffers: List<TensorBuffer>? = null

    data class PredictionResult(
        val label: String,
        val confidence: Float
    )

    init {
        try {
            // Cargar modelo LiteRT compilado directamente desde los assets
            model = CompiledModel.create(context.assets, "model.tflite")
            
            // Inicializar buffers de entrada/salida
            model?.let {
                inputBuffers = it.createInputBuffers()
                outputBuffers = it.createOutputBuffers()
            }
            
            // Cargar etiquetas JSON
            loadLabels()
            
            isModelLoaded = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadLabels() {
        try {
            val jsonString = context.assets.open("labels.json").bufferedReader().use { it.readText() }
            val jsonArray = JSONArray(jsonString)
            val list = mutableListOf<String>()
            for (i in 0 until jsonArray.length()) {
                list.add(jsonArray.getString(i))
            }
            labels = list
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun predict(landmarks: FloatArray): PredictionResult {
        val modelInstance = model
        val inBufs = inputBuffers
        val outBufs = outputBuffers
        
        if (!isModelLoaded || modelInstance == null || inBufs == null || outBufs == null || labels.isEmpty()) {
            return PredictionResult("-", 0f)
        }

        try {
            // Escribir datos de entrada
            inBufs[0].writeFloat(landmarks)
            
            // Ejecutar inferencia
            modelInstance.run(inBufs, outBufs)
            
            // Leer predicciones
            val confidences = outBufs[0].readFloat()
            
            // Encontrar clase con mayor confianza
            var maxIdx = -1
            var maxConfidence = -1f
            for (i in confidences.indices) {
                if (confidences[i] > maxConfidence) {
                    maxConfidence = confidences[i]
                    maxIdx = i
                }
            }

            return if (maxIdx != -1 && maxIdx < labels.size) {
                PredictionResult(labels[maxIdx], maxConfidence)
            } else {
                PredictionResult("-", 0f)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return PredictionResult("-", 0f)
        }
    }

    fun close() {
        model?.close()
    }
}
