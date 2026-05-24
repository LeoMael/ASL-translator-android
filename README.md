# ASL Translator Android

## Instalación Rápida (APK de Depuración)

Si deseas probar la aplicación de manera inmediata en tu dispositivo físico, puedes descargar e instalar directamente el archivo ejecutable compilado en modo de depuración que se incluye en este repositorio:

*   **Descarga directa:** [asl-translator-debug.apk](apk/asl-translator-debug.apk) (ubicado en la carpeta `apk/` de la raíz del proyecto).

---

## Descripción del Proyecto

Este proyecto es una aplicación móvil nativa para Android diseñada para la traducción en tiempo real del Lenguaje de Señas Americano (ASL) a través de la cámara del dispositivo. 

El sistema detecta los puntos de referencia de la mano de forma local mediante Google MediaPipe y clasifica la seña resultante a través de un modelo personalizado de LiteRT (TensorFlow Lite), operando de manera 100% offline y garantizando la privacidad del usuario al no requerir permisos de red.

---

## Origen del Modelo y Rendimiento

### Origen del Clasificador
*   El clasificador neuronal de señas (`model.tflite`) integrado en este proyecto bajo el directorio `app/src/main/assets/model.tflite` proviene del proyecto anterior del autor: [ASL-translator-Free](https://github.com/LeoMael/ASL-translator-Free).
*   El detector de landmarks de mano (`hand_landmarker.task`) es suministrado directamente por Google MediaPipe.
*   El mapeo de categorías de salida se realiza mediante el diccionario local `labels.json`.

### Rendimiento en Hardware (Poco X7 Pro)
*   **Inferencia Local:** El sistema ejecuta el procesamiento de MediaPipe y la clasificación de LiteRT localmente en la CPU/GPU del dispositivo.
*   **Optimización en Poco X7 Pro:** En pruebas reales bajo este dispositivo, la aplicación mantiene una tasa de cuadros estable de 30 FPS (límite de captura de la cámara), con una latencia de inferencia inferior a 8 milisegundos por frame, sin presentar sobrecalentamiento ni estrangulamiento térmico (thermal throttling).

---

## Guía de Señas de Referencia y Variación de la Letra M

### Alfabeto de Referencia
La aplicación se basa en el alfabeto oficial del Lenguaje de Señas Americano (ASL) ilustrado en la siguiente referencia:
*   **Imagen de referencia:** https://www.ai-media.tv/wp-content/uploads/ASL_Alphabet.jpg

### Consideración Especial del Modelo: Letra M
*   **Variación del Gesto:** A diferencia del estándar de ASL tradicional (donde los dedos se doblan sobre el pulgar de forma lateral), el clasificador utilizado requiere que la letra **M** se realice posicionando el puño cerrado mostrando la cara de los nudillos directamente hacia el sensor de la cámara (es decir, dando la otra cara del puño).

### Guía Visual Offline
*   La aplicación incluye un visor interactivo local de la tabla de referencia (`asl_alphabet.jpg`) en la carpeta de recursos de la aplicación (`file:///android_asset/asl_alphabet.jpg`), permitiendo su consulta sin necesidad de conexión a internet.
*   Se renderiza mediante un componente WebView nativo configurado con acceso seguro a archivos locales (`allowFileAccess = true`) y soporte para gestos táctiles de zoom (pinch-to-zoom).

---

## Arquitectura del Sistema

La aplicación sigue el patrón de diseño **MVVM (Model-View-ViewModel)** en combinación con Jetpack Compose para la interfaz de usuario, asegurando un desacoplamiento claro entre la lógica de negocio, el procesamiento de la cámara y la interfaz gráfica.

### Capa de Vista (View)
*   **ASLAppScreen.kt:** Implementa la interfaz gráfica principal con Jetpack Compose. Inicializa el ciclo de vida de la cámara (CameraX), renderiza el overlay gráfico de la mano dibujando las articulaciones sobre la superficie de vista, y despliega los componentes interactivos como el modal de configuración (`ModalBottomSheet`) y el diálogo de la guía visual.

### Capa de Vista-Modelo (ViewModel)
*   **TranslationViewModel.kt:** Centraliza y mantiene el estado reactivo de la aplicación. Maneja el flujo de predicciones, el procesamiento de texto (acumulación, borrado, deshacer), los contadores estadísticos de la sesión (Palabras por Minuto, conteo de caracteres, frecuencia de letras) y el ciclo de vida del sintetizador de voz (Text-to-Speech).

### Capa de Modelo y Clasificación (Model)
*   **ASLClassifier.kt:** Encapsula la interacción con el intérprete de LiteRT (TensorFlow Lite). Carga la definición de etiquetas desde `labels.json` y ejecuta la inferencia sobre el tensor de entrada mapeando el resultado con mayor nivel de confianza.
*   **HandLandmarkerHelper.kt:** Administra el ciclo de vida de la API MediaPipe Tasks Vision. Inicializa el detector de landmarks y procesa los frames de video de manera asíncrona mediante un ejecutor de un solo hilo (`Executors.newSingleThreadExecutor()`).

---

## Especificaciones Técnicas y Algoritmos

### 1. Pipeline de Procesamiento y Normalización de Coordenadas
Para lograr una correcta clasificación, las coordenadas tridimensionales de la mano provistas por MediaPipe en formato nativo del sensor de la cámara se someten a un proceso de normalización matemática:
*   **Alineación Espacial (Rotación):** Convierte las coordenadas 2D según la rotación física del sensor (90, 180 o 270 grados) para asegurar que la mano siempre se procese verticalmente.
*   **Espejado de Coordenadas (Mirroring):** Resuelve el cambio físico de perspectiva entre la cámara frontal y trasera. Se calcula la distancia horizontal relativa a la muñeca usando la fórmula `wristX - lmX` de manera uniforme en ambos sensores, asegurando que las señas no se inviertan al cambiar de cámara.
*   **Escalado de Relación de Aspecto:** Compensa la diferencia entre el tamaño del lienzo de entrenamiento (relación 4:3) y la resolución de la cámara en pantallas verticales de smartphones, aplicando factores correctores (`scaleX = 0.75f` y `scaleY = 1.3333f`).
*   **Invariancia de Traslación (Centrado Relativo):** Resta la coordenada 3D de la muñeca (`wrist`) a cada uno de los 20 landmarks restantes de la mano, convirtiendo las coordenadas absolutas de la pantalla en relativas a la muñeca.

### 2. Estabilización de Inferencia
Para evitar lecturas fluctuantes y falsos positivos causados por el ruido del sensor o el movimiento de la mano, se implementa un filtro de suavizado temporal:
*   **Cola de Consistencia (Buffer):** Se almacenan las últimas 25 predicciones en una cola de tipo `ArrayDeque`.
*   **Umbral de Inferencia:** Solo se confirma e imprime un carácter en la pantalla si el mismo valor se repite con un mínimo de 80% de coincidencia dentro del búfer de predicciones (equivalente a sostener la seña de forma estable durante aproximadamente 650 milisegundos).

### 3. Sistema de Borrado Inteligente (Delete)
El borrado de texto simula el comportamiento físico de un teclado mediante los siguientes estados temporales basados en pulsaciones continuas:
*   **Primer borrado:** Se elimina la última letra de forma instantánea al detectar la seña de borrado.
*   **Retardo inicial (Repeat Delay):** Se introduce una pausa de 1.2 segundos para evitar que la persistencia accidental de la mano borre múltiples letras.
*   **Borrado rápido:** Si la seña se mantiene, se eliminan caracteres individuales cada 500 milisegundos.
*   **Borrado por palabras:** Tras mantener la seña por 2.5 segundos, el sistema pasa a borrar palabras completas cada 1000 milisegundos.
*   **Limpieza total (Reset):** A los 5.5 segundos de detección ininterrumpida, se ejecuta un limpiado total del texto en pantalla.

### 4. Sistema de Deshacer (Undo) de un Nivel
Almacena temporalmente el estado anterior del texto y la configuración de palabras antes de operaciones destructivas (como el borrado manual, borrado por señas o reinicio de sesión), permitiendo al usuario revertir el cambio de inmediato mediante la acción correspondiente.

---

## Requisitos de Compilación y Configuración de Gradle

*   **Compilación SDK (compileSdk):** 36 (Compatible con Android 15 y APIs de previsualización de Android 16)
*   **SDK Mínimo (minSdk):** 25 (Android 7.1.1 Nougat)
*   **SDK Objetivo (targetSdk):** 36
*   **Versión Gradle:** 8.7 o superior
*   **Versión de JDK:** JDK 17 (o compatible con Java 11)
*   **Soporte de Páginas de Memoria de 16 KB:** El uso de empaquetado heredado nativo (`jniLibs.useLegacyPackaging = true`) y las dependencias actualizadas garantizan compatibilidad absoluta con dispositivos con tamaño de página de memoria de 16 KB (requerido a partir de Android 15).

---

## Instrucciones de Construcción y Despliegue desde Código Fuente

1. Clonar el repositorio en la máquina local.
2. Abrir el proyecto en Android Studio (Ladybug o superior recomendado).
3. Habilitar la depuración USB en el dispositivo Android.
4. Ejecutar el proyecto mediante Android Studio o mediante línea de comandos:
   ```bash
   ./gradlew assembleDebug
   ```
