# AUT-80 — Backup de seguridad y auditoría de código muerto / recursos huérfanos

> **Modo:** 100 % **solo lectura** sobre el código fuente y recursos. No se borró ni modificó ningún archivo de la app.

## 1. Backup de seguridad verificado

- **Commit base:** `7edf0a9e62b932639e2f882f8c6690c3467311cc` (`AUT-79`, APK #99, `versionCode=66`, `74.75 MiB`).
- **Tag anotado local:** `backup-pre-aut80-cleanup` (objeto `e8715c721202cba0ad798cb721193f2adac12074` → `7edf0a9`).
- **Git bundle completo (`--all`, 102 refs, `verify: okay`):**
  - Ruta: `C:\Users\Gian\Desktop\ChessVoice-backup-7edf0a9.bundle`
  - Tamaño: `214,579,898 B` (`204.64 MiB`)
  - SHA-256: `ed9f7b973098a68f7a0cd9cf03816042790e15eb6816c1033409a0baeb44f153`

## 2. Radiografía real del APK #99 (`74.75 MiB`)

### Recursos y assets huérfanos
- **`app/src/main/res/raw/`:** `18` archivos (`1,757,557 B`), **`0` huérfanos** (todos referenciados: `5 bg_elec_*.ogg` + `13 *.wav`).
- **`app/src/main/res/drawable*/`:** `149` archivos (`1,527,794 B`), **`0` huérfanos** (todos referenciados).
- **`bg_mot_*` en código/recursos:** **`0` restos**.

### Top peso comprimido dentro del APK #99

| Componente | Entradas | Comprimido en APK | Notas |
|---|---:|---:|---|
| `assets/vosk-model-small-es` | 15 | **`37.97 MiB`** | STT español offline obligatorio (50.8 % del APK) |
| `lib/*/libsherpa-onnx-jni.so` | 2 | **`16.29 MiB`** | `arm64-v8a` `8.57 MiB` + `armeabi-v7a` `7.72 MiB` (voz neuronal) |
| `lib/*/libvosk.so` | 2 | **`6.12 MiB`** | `arm64-v8a` `3.11 MiB` + `armeabi-v7a` `3.01 MiB` |
| **`lib/*/libtensorflowlite_jni.so`** | **2** | **`3.11 MiB`** | **`arm64-v8a` `1.67 MiB` + `armeabi-v7a` `1.44 MiB` (`6.85 MiB` raw)** — **solo usado por `LiteRtOtbModelRunner.kt` (laboratorio OTB desactivado en release)** |
| `classes.dex` | 1 | `2.71 MiB` | Tras R8 (`usage.txt`: `30,090` clases podadas, `981` de `com.chessvoice.*`) |
| `assets/books/` | 2 | `1.92 MiB` | `rodent.bin` (`1.63 MiB`) + `gm2001.bin` (`0.29 MiB`) |
| `res/*.ogg` | 5 | `1.49 MiB` | 5 pistas electrónicas CC0 (`AUT-75`) |
| `res/*.webp` | 135 | `1.37 MiB` | Piezas, avatares y fondos de tema |
| `res/*.png` | 223 | `0.73 MiB` | Iconos sistema / Material / Play Services |
| `assets/tactics/` | 168 | `0.71 MiB` | 167 PGNs + `tactics_index.json` |
| `res/*.wav` | 13 | `0.18 MiB` | Efectos de tablero, reloj y burbuja (`res/bC.wav`, `3,200 B`) |

## 3. Lista priorizada de hallazgos («cadáveres» y oportunidades)

### A. **Mayor impacto REAL en el APK** (requiere decisión de arquitectura / flavor)
1. **Aislar `libs.google.ai.edge.litert` (`libtensorflowlite_jni.so`) solo en `otbCameraLab`:**
   - Referencia única en producción: `app/src/main/java/com/chessvoice/app/otb/LiteRtOtbModelRunner.kt` (y su test `LiteRtOtbModelRunnerTest.kt`).
   - En builds release con `-PenableOtbCameraLab=false`, LiteRT sigue empaquetándose inútilmente.
   - **Ahorro real estimado en APK:** **`~3.11 MiB` comprimidos** (`~6.85 MiB` sin comprimir).
2. **(Opcional futuro) AAB (Play App Bundle) por ABI (`arm64-v8a` vs `armeabi-v7a`):**
   - Evitaría entregar `armeabi-v7a` (`12.91 MiB`) a dispositivos 64-bit. No es código muerto, sino empaquetado.

### B. **SEGURO borrar en una limpieza futura (`AUT-81`) — solo limpieza de repo / build**
| Elemento | Tamaño repo | Impacto APK | Razón |
|---|---:|---:|---|
| `scripts/generate_motivating_music.py` | `8.1 KiB` | `0 B` | Reemplazado por `generate_electronic_music.py` en `AUT-75`. |
| `app/src/main/java/com/chessvoice/app/core/engine/NnueAssetManager.kt` + `NnueAssetManagerTest.kt` (+ 2 líneas en `OfflineEngineTest.kt`) | `~10 KiB` | `0 B` (R8 ya lo poda) | Reemplazado por `NnuePackManager` (`AUT-66`); confirmado en `usage.txt`. |
| Comentarios obsoletos (`mozart` en 2 archivos, `beethoven` en 1 archivo) | `< 1 KiB` | `0 B` | Textos de documentación obsoletos tras `AUT-74`/`AUT-75`. |
| Menciones de comentario `Bluetooth` en 2 archivos (`TwoPlayerRealTransports.kt`, `TwoPlayerMatchScreen.kt`) | `< 1 KiB` | `0 B` | Sin `BluetoothAdapter` en DEX; solo limpiar si se decide tocar esos archivos (NO tocar `TwoPlayerMatchScreen.kt` innecesariamente). |

### C. **PRECAUCIÓN — NO borrar sin revisar tests / reflexión / JSON / `-keep`**
- **`core-personalities/.../ScalablePersonalityArchitecture.kt` (`9.8 KiB`):** sin llamadores en `src/main` pero **usado y probado** por `PersonalitiesTest.kt` (codec para packs futuros). R8 ya lo poda del APK.
- **`app/src/main/java/com/chessvoice/app/otb/*` y `OtbCameraScreen.kt`:** laboratorio experimental opcional tras `-PenableOtbCameraLab`; si se quiere conservar para desarrollo futuro, mantener el código pero mover la dependencia `litert` al flag/flavor.
- **Clases listadas en `usage.txt`:** `usage.txt` de R8 incluye clases `com.chessvoice.*` cuyos métodos no usados se podaron (incl. `MainActivity`, `BackgroundMusicManager`, `BoardSoundManager`, etc.) — **NO significa** que el archivo esté muerto.

### D. **NO TOCAR (falsos positivos / activos críticos)**
- **`app/src/main/java/com/chessvoice/app/ui/screens/TwoPlayerOfflineCenteredLayout.kt` (`40.6 KiB`):** el escaneo heurístico lo listó por sintaxis `@Composable internal fun`, pero **SÍ está activo** en `TwoPlayerMatchScreen.kt:1442`.
- **`res/raw/*` (18 archivos) y `res/drawable*` (149 archivos):** 100 % activos.
- **`assets/vosk-model-small-es`, `assets/books/`, `assets/tactics/` (167 PGNs):** activos e imprescindibles.

## 4. Estimación realista de ahorro total

| Tipo de ahorro | Estimación realista |
|---|---:|
| **En el APK (código muerto actual)** | **`~0 KiB`** (R8 ya poda `NnueAssetManager` y no hay recursos huérfanos) |
| **En el APK (aislando LiteRT/TFLite fuera de release sin OTB lab)** | **`~3.11 MiB`** comprimidos (`74.75 MiB` → **`~71.6 MiB`**) |
| **En el repositorio / compilación** | `~18–20 KiB` (scripts y clases sustituidas por `AUT-66`/`AUT-75`) |
| **Vía AAB por ABI (futuro Play Store, no borrado)** | `~12.9 MiB` menos por usuario 64-bit (`~58–59 MiB` en `arm64-v8a`) |
