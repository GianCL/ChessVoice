# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-22** · Fase activa: **AUT-CHESSVOICE-12I (Laboratorio experimental ASR)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12H | `E:\Proyectos\ChessVoice-AUT12H` (`a62186e`, `release/reyes-del-ajedrez-1.2-voice-adaptativa`) | VERIFICADO (intacto) |
| Worktree AUT-12I | `E:\Proyectos\ChessVoice-AUT12I` (`release/reyes-del-ajedrez-1.2-laboratorio-voz`) | VERIFICADO (rama experimental aislada) |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`SHA-256: 4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| ABIs distribuidas | `arm64-v8a` (16 KiB OK) + `armeabi-v7a` (`0x1000` válido 32 bits) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin ligero/humanizado (19 personalidades) | VERIFICADO (sin cambios en AUT-12I) |

---

## 2. Arquitectura de voz y motores ASR (AUT-12I)

| Motor | Estado | Licencia | Peso modelo | Confianza nativa | Keyterms / Gramática |
|---|---|---|---|---|---|
| **Vosk Small ES 0.42** | Referencia estable (incluido) | Apache 2.0 | ~39 MB ZIP (incluido en APK) | Sí (FST N-best) | Gramática cerrada FST |
| **Moonshine Tiny Streaming ES (34M)** | Experimental (descarga opcional) | **MIT** (código + pesos) | **30.82 MiB** (`32,316,573 B`, externo) | No (`hasNativeConfidence=false`) | `setKeyterms` (`ChessKeytermsCatalog`) |
| **Moonshine Small Streaming ES (123M)** | Experimental (descarga opcional) | **MIT** (código + pesos) | **116.16 MiB** (`121,800,392 B`, externo) | No (`hasNativeConfidence=false`) | `setKeyterms` (`ChessKeytermsCatalog`) |
| **Android SpeechRecognizer On-Device** | Experimental (respaldo OS) | Sistema (Google/OEM) | 0 MB en APK (paquete del OS) | Depende del OEM | Sin gramática |

**Regla de arquitectura:** solo **1 motor ASR pesado** reside en RAM a la vez (`AndroidVoiceBridge.setActiveAsrEngine(...)`). Nunca se embeben modelos pesados de Moonshine en el APK; se descargan bajo demanda desde `download.moonshine.ai` (`quantized_26_08_24`) y funcionan 100 % offline tras su instalación.

---

## 3. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-NATURAL-CANDIDATO.apk` | AUT-12F | 123.12 | (en informe 12F) | Voz directa breve, `Nueva partida`, `Ver/Ocultar posición`, FGS mic |
| `ReyesDelAjedrez-1.2-VOZ-INTELIGENTE-R2-CANDIDATO.apk` | AUT-12G | 123.13 | (en informe 12G) | 7 correcciones pantalla apagada + capturas naturales y abreviadas |
| `ReyesDelAjedrez-1.2-VOZ-ADAPTATIVA-CANDIDATO.apk` | AUT-12H | 123.14 | (en informe 12H) | VAD vocal corta, inteligencia contextual, aprendizaje provisional, permisos |
| **`ReyesDelAjedrez-1.2-LABORATORIO-VOZ-CANDIDATO.apk`** | **AUT-12I** | **138.87** | `473eb8c931823bf8…` | **Laboratorio de voz experimental, Moonshine MIT opcional, trazas exportables TXT, Golden Audio Suite** |

---

## 4. Hallazgos técnicos verificados en AUT-12I

1. **Dependencia nativa Moonshine (`ai.moonshine:moonshine-voice:0.1.6`):** requiere invocar `JNI.ensureLibraryLoaded()` antes de `JNI.moonshineGetVersion()` / `loadFromFiles()` / `ensureModelPresent()`. Verificado `Success(30000)` en Android 17 tanto Debug como Release R8.
2. **Alineación 16 KiB ELF `PT_LOAD`:** las 8 librerías `arm64-v8a` dentro del APK Release (`libstockfish.so`, `librodent.so`, `libvosk.so`, `libmoonshine.so`, `libmoonshine-jni.so`, `libonnxruntime.so`, `libjnidispatch.so`, `libandroidx.graphics.path.so`) cumplen `min_align = 0x4000`, y `zipalign -c -P 16 4` devuelve `OK`.
3. **Regresión R8 detectada y corregida:** `moonshine-voice` incluye `androidx.work` transitivamente; sin reglas keep para `RoomDatabase` / `WorkDatabase_Impl` / `ListenableWorker` / `androidx.startup.**`, el APK Release cerraba al arrancar (`WorkDatabase.canonicalName`). Corregido en `app/proguard-rules.pro` y re-verificado en frío (`1693 ms`, `0` crashes).
4. **Hallazgo real de parser:** `«repite jugada»` (sin artículo «la») no coincidió en ninguno de los 3 motores (`6/6` veces) porque `SpanishChessVoice.kt` solo tiene `"repite la jugada"` / `"repetir jugada"`. Registrado para corrección puntual en la siguiente iteración (sin alterar los números crudos de AUT-12I).
5. **Comparativa TTS sintética (NO voz humana física):** en `es-MX` (Sabina, 23 frases), **Moonshine Tiny ES (34M, 30.82 MiB)** logró `21/23 (91.3%)` frente a `19/23 (82.6%)` de Vosk y `18/23 (78.3%)` de Moonshine Small ES (123M), con `0` movimientos incorrectos y `0` falsas activaciones en los tres motores.

---

## 5. Pendientes explícitos antes de promover un motor predeterminado

- **PENDIENTE (prueba física Redmi Note 10 Pro):** instalar `ReyesDelAjedrez-1.2-LABORATORIO-VOZ-CANDIDATO.apk`, descargar `Moonshine Tiny Streaming ES (34M)`, probar `«E cuatro»`, `«E tres»`, `«Peón por peón»`, `«Caballo efe tres»`, `«Enroque corto/largo»` con voz humana real (y con pantalla apagada), exportar el diagnóstico TXT desde el Laboratorio y compartir los resultados.
- **PENDIENTE (corrección mínima de parser):** añadir `"repite jugada"` en `SpanishChessVoice.kt` y evaluar si conviene cubrir segmentaciones neuronales de Moonshine (`"en roque"`, `"al fin"`, `"damache"`, `"es cinco"`) únicamente tras confirmar el comportamiento en audio humano real.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión, integración de Supertonic/Maia-3, ni inicio de AUT-13.
