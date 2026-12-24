# Reyes del Ajedrez (tecnología Chess Voice)

**Entrenamiento profesional de ajedrez · Entrena como un maestro.** Entrenador autónomo de ajedrez con tecnología de control por voz **Chess Voice** en español para Android, diseñado especialmente para entrenar con **tablero físico** o tablero digital, **100 % gratuito y sin conexión**.

## Características principales

- **Arquitectura híbrida local Stockfish 19 NNUE + Rodent IV 0.33:** Ejecución nativa offline (`arm64-v8a` 16 KiB y `armeabi-v7a`) con red NNUE oficial compartida (`nn-1a298aa575a0.nnue`) y respaldo interno en Kotlin puro (`LocalAlphaBetaEngine`).
- **16 personalidades originales** (hoja de ruta escalable hasta 100+): perfiles diferenciados de estilo, repertorios SQLite por color con transposiciones y fuerza estimada (*Lucas Soto* a *Valeria Paz*).
- **Control por voz en español sin conexión (Vosk + TTS local):**
  - Modo manual (pulsar para hablar) y escucha continua voluntaria.
  - Validación estricta contra jugadas legales (nunca ejecuta jugadas ilegales; solicita aclaración en ambigüedades).
  - Modo dedicado para **tablero físico** manos libres con 4 estados de voz diferenciados (`Escuchando`, `Pensando`, `Hablando`, `Desactivado`).
- **Entrenamiento de tácticas, historial, análisis real con Stockfish y estadísticas reales** (sin datos ficticios).
- **Tema Oscuro y Tema Claro**, 3 conjuntos de piezas abiertas (**Cburnett**, **Mérida**, **Kosal**) y 5 paletas de tablero (**Verde y Crema** por defecto).
- **Actualizaciones seguras mediante GitHub Releases (`GianCL/ChessVoice`):**
  - Canal oficial configurado automáticamente en cada dispositivo.
  - Descarga HTTPS estricta limitada a dominios oficiales de GitHub.
  - Verificación de integridad **SHA-256**, **verificación criptográfica real de firma APK v2/v3** (firma RSA/ECDSA + certificado X.509 + resumen por bloques de 1 MiB de todo el archivo), `packageName`, `minSdkVersion` y protección anti-downgrade (`versionCode`).
  - Compatible con **Android 8.0 (API 26)**, **Android 9 (API 28)** y superiores, preservando partidas, preferencias, tácticas y estadísticas.

## Compilación y automatización de lanzamientos

Requisitos: JDK 17+, Android SDK (`compileSdk 37`, `minSdk 26`).

```powershell
# Ejecutar pruebas completas, Lint Release y compilar APK
.\gradlew.bat :core-chess:test :core-engine:test :core-personalities:test :core-voice:test :core-data:test :app:assembleRelease :app:testDebugUnitTest :app:lintRelease

# Preparar un lanzamiento local verificado (sin publicar remotamente)
.\scripts\prepare_release.ps1 -VersionName "1.0" -VersionCode 1 -Notes "Primera versión oficial."
```

> Las claves de firma Release se mantienen siempre fuera del repositorio (`~/.chessvoice-keys/keystore.properties` o variables de entorno `CHESSVOICE_KEYSTORE_*`) y nunca se incluyen en Git.

## Licencias y código fuente correspondiente

Consulta el detalle completo de licencias, atribuciones y enlaces al código fuente correspondiente (Stockfish 19 GPLv3, Rodent IV 0.33 GPLv3, piezas Cburnett/Mérida GPLv2+, Kosal CC BY 4.0, Vosk Apache 2.0) en [LICENSES/LICENSES.md](LICENSES/LICENSES.md) y [LICENSES/Copying_Stockfish_GPLv3.txt](LICENSES/Copying_Stockfish_GPLv3.txt).
