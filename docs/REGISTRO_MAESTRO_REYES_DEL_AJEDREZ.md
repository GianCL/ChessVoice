# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12N (Earcon corto sintetizado de 180 ms en vez de TTS «Repite.»)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12L | `E:\Proyectos\ChessVoice-AUT12L` (`3c24b8c`) | VERIFICADO (intacto) |
| Worktree AUT-12M | `E:\Proyectos\ChessVoice-AUT12M` (`75f8485`) | VERIFICADO (intacto) |
| **Worktree AUT-12N** | **`E:\Proyectos\ChessVoice-AUT12N`** (`release/reyes-del-ajedrez-1.2-voice-sonido-repite`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B`, `compile = 3 ms`, `reset = 0 ms`) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12N) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-VOSK-PULIDA-CANDIDATO.apk` | AUT-12J | 123.17 | `f3651a1d9b290e6b…` | Sin Moonshine/ONNX (−15.70 MiB), `«repite jugada»`, UI sin solapamiento |
| `ReyesDelAjedrez-1.2-VOZ-CONTEXTUAL-CANDIDATO.apk` | AUT-12K | 123.17 | `e5d5b96146cb2d5c…` | Fix real `e3 → c2c3`, inferencia determinista `<pieza> <fila/col>` |
| `ReyesDelAjedrez-1.2-VOZ-NOTACIONES-CANDIDATO.apk` | AUT-12L | 123.17 | `1afbb1ac33580235…` | Notaciones universales (`dxc6`, `de por ce seis`, coronaciones, `cero cero`), `5,892 B / 3 ms` |
| `ReyesDelAjedrez-1.2-VOZ-REPORTE-G-CANDIDATO.apk` | AUT-12M | 123.18 | `9f78b5ed851202f7…` | `VoiceFailureReportLog` (máx. 200, sin audio/PII) exportable a `.txt`, VAD `240/360 ms`, columna `g` |
| **`ReyesDelAjedrez-1.2-VOZ-SONIDO-CANDIDATO.apk`** | **AUT-12N** | **123.18** | **`11ce14a931f25042…`** | **Earcon sintetizado `voice_repeat_cue.wav` (16 kHz, mono, 16-bit, 180 ms, `5,804 B`), `VoiceCuePlayer` (`SoundPool`, `USAGE_ASSISTANCE_SONIFICATION`), guardia half-duplex `250 ms`, selector *Sonido corto* / *Voz «Repite»*, TXT `(AUT-12N)`** |

---

## 3. Cambios verificados en AUT-12N

1. **Earcon corto sintetizado (`app/src/main/res/raw/voice_repeat_cue.wav`):** `16,000 Hz`, mono, `PCM 16-bit`, `2,880` muestras, **`180 ms`**, **`5,804 B`** (doble pulso suave descendente `380 Hz → 290 Hz` con envolvente coseno sin clics + 12 % de 2.º armónico). Empaquetado como `res/C0.wav` (`5,804 B`) en el APK Release.
2. **Reproductor dedicado (`VoiceCuePlayer.kt`):** `SoundPool` con `AudioAttributes.USAGE_ASSISTANCE_SONIFICATION` / `CONTENT_TYPE_SONIFICATION`, precarga asíncrona única, deduplicación `80 ms` y liberación limpia en `release()`.
3. **Coordinación half-duplex:** `voiceBridge.notifyBoardSoundPlayed(180L)` → `HalfDuplexVoiceCoordinator.onSoundEffectPlayed(180L)` activa guardia de **`250 ms`** (`180 + 70 ms`) sin reiniciar Vosk.
4. **Preferencia y UI:** `AppPreferences.useSoundCueForRepeat: Boolean = true` (predeterminado **Sonido corto**), selector en `SettingsScreen.kt` (*Sonido corto* con vista previa inmediata vs *Voz «Repite»* como respaldo). Conserva `feedbackBanner = "Repite."` y registro automático en `VoiceFailureReportLog`.
5. **Cabeceras TXT `(AUT-12N)`:** actualizadas en `VoicePipelineDiagnosticsLog.kt`, `VoiceFailureReportLog.kt` y `ChessVoiceController.kt`.
6. **Verificación:** **`166` tests JVM** (`0` fallos, `0` errores, `3` omitidos), **`lintRelease` `0` errores / `0` advertencias**, **`5/5` tests instrumentados Android 17** (`OK (5 tests)`, `5.031 s`, incluyendo `SoundPool.load(R.raw.voice_repeat_cue)` con `status=0`), `zipalign -c -P 16 4` PASS, `5/5` `.so` `arm64-v8a` a `0x4000`, `0` librerías prohibidas.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-SONIDO-CANDIDATO.apk` en **Redmi Note 10 Pro** y **Samsung Galaxy A12 (3 GB)**; probar el earcon ante jugadas no entendidas/ambiguas en `DIRECT_MODE`, confirmar que Vosk no se escucha a sí mismo, probar el cambio *Sonido corto* ↔ *Voz «Repite»* en Ajustes y verificar la cabecera `(AUT-12N)` al exportar el reporte de fallos `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
