# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12M (Movimientos cortos de peón a1–h8, columna g, VAD ágil y «Repite» inmediato)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12J | `E:\Proyectos\ChessVoice-AUT12J` (`f64e069`) | VERIFICADO (intacto) |
| Worktree AUT-12K | `E:\Proyectos\ChessVoice-AUT12K` (`24f75d4`) | VERIFICADO (intacto) |
| Worktree AUT-12L | `E:\Proyectos\ChessVoice-AUT12L` (`3c24b8c`) | VERIFICADO (intacto) |
| **Worktree AUT-12M** | **`E:\Proyectos\ChessVoice-AUT12M`** (`release/reyes-del-ajedrez-1.2-voice-peones-columna-g`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B`, `compile = 2 ms`, `reset = 0 ms`) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12M) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-NATURAL-CANDIDATO.apk` | AUT-12F | 123.12 | (en informe 12F) | Voz directa breve, `Nueva partida`, `Ver/Ocultar posición`, FGS mic |
| `ReyesDelAjedrez-1.2-VOZ-INTELIGENTE-R2-CANDIDATO.apk` | AUT-12G | 123.13 | (en informe 12G) | 7 correcciones pantalla apagada + capturas naturales |
| `ReyesDelAjedrez-1.2-VOZ-ADAPTATIVA-CANDIDATO.apk` | AUT-12H | 123.14 | (en informe 12H) | VAD vocal corta, inteligencia contextual, permisos adaptativos |
| `ReyesDelAjedrez-1.2-LABORATORIO-VOZ-CANDIDATO.apk` | AUT-12I | 138.87 | `473eb8c931823bf8…` | Benchmark experimental Moonshine vs Vosk + trazas TXT |
| `ReyesDelAjedrez-1.2-VOZ-VOSK-PULIDA-CANDIDATO.apk` | AUT-12J | 123.17 | `f3651a1d9b290e6b…` | Sin Moonshine/ONNX (−15.70 MiB), `«repite jugada»`, UI sin solapamiento |
| `ReyesDelAjedrez-1.2-VOZ-CONTEXTUAL-CANDIDATO.apk` | AUT-12K | 123.17 | `e5d5b96146cb2d5c…` | Fix real `e3 → c2c3`, inferencia determinista `<pieza> <fila/col>` |
| `ReyesDelAjedrez-1.2-VOZ-NOTACIONES-CANDIDATO.apk` | AUT-12L | 123.17 | `1afbb1ac33580235…` | Notaciones universales (`dxc6`, `de por ce seis`, coronaciones, `cero cero`), `5,892 B / 3 ms`, TXT `(AUT-12L)` |
| **`ReyesDelAjedrez-1.2-VOZ-PEONES-G-CANDIDATO.apk`** | **AUT-12M** | **123.17** | **`9c78d9d6afa81390…`** | **VAD ágil (`240/360 ms`, `140 ms` poll), refuerzo a–h y columna g (`ge/je`, `gxf6`, piezas en g), consenso N-best dominante `>= 0.60f`, `«Repite.»` inmediato en `DIRECT_MODE`, gramática `6,432 B / 2 ms`, TXT `(AUT-12M)`** |

---

## 3. Cambios verificados en AUT-12M

1. **VAD más ágil para peones cortos (2 palabras):** en `HighPrecisionVoskAudioEngine.kt`, `fastHangoverMs` `290 → 240 ms`, `normalHangoverMs` `460 → 360 ms`, muestreo `partialResult` JNI `160 → 140 ms` (~7 Hz) y detector `isCompleteShortPawnSquare(content)` para cerrar rápidamente frases completas como `"a cuatro"`, `"e tres"`, `"e cuatro"`, `"ce cinco"`, `"ge cuatro"`, `"je cuatro"`, `"hache cuatro"` sin recortar frases largas de desambiguación.
2. **Columnas `a–h` completas y refuerzo específico de la columna `g`:** `FILE_VARIANTS` ampliado (`0: a/ah/ha`, `4: e/eh/he`, `6: ge/je/jota`), `FILE_MAP` ampliado con `"ah" to 0` en `SpanishChessVoice.kt` y `NaturalChessIntentResolver.kt`, `CONFUSABLE_FILE_GROUPS` incluye `setOf(6, 5)` (`ge/je` vs `efe`), y `cachedCompactRuntimeGrammarJson` reforzada con jugadas de peón, capturas (`ge por efe seis`, `ge equis efe seis`, `je por efe seis`, `ge por hache seis`, `peón ge por efe seis`) y piezas en columna g (`caballo ge tres`, `alfil ge cinco`, `dama ge cuatro`, `torre ge uno`), además de pares de captura `"je"`.
3. **Consenso N-best cuando top-1 es un fragmento incompleto:** en las rutas `1b)` y fallback de `parseWithAlternatives`, si la hipótesis #1 es `Unrecognized` (p. ej. `"cuatro"`), se resuelve una jugada legal inequívoca con `gap >= 0.15f && ((agreeing >= 2 && best.value >= 0.55f) || best.value >= 0.60f)`, manteniendo intactos `DIRECT_MODE` **`0.55f / gap 0.15f`** e `isHighConfidenceUniqueMatch` **`0.92f / 0.16f`**.
4. **`«Repite.»` inmediato en `DIRECT_MODE`:** en `ChessVoiceController.kt`, cuando `handleGameVoiceInput` obtiene `VoiceUtteranceOutcome.Unrecognized`, en `DIRECT_MODE` muestra `feedbackBanner = "Repite."` y lo anuncia brevemente con TTS (asunto de exportación actualizado a `AUT-12M`).
5. **Gramática compacta Vosk y cabecera TXT:** **`6,432 B`** (`6.28 KiB`, `+540 B` vs `5,892 B`, muy por debajo de `10 KB`), compilación **`2 ms`**, reset **`0 ms`** en Android 17. Cabecera de diagnóstico exportado: `(AUT-12L)` → **`(AUT-12M)`**.
6. **Pruebas y verificación:** `161/161` tests JVM (`0` fallos, `0` errores, `3` omitidos), `lintRelease` con `0` errores y `0` advertencias, `5/5` tests instrumentados Android 17 (`OK (5 tests)` en `3.143 s`), APK `129,154,542 B` (`123.17 MiB`), `zipalign -c -P 16 4` PASS, `5/5` `.so` `arm64-v8a` alineados a `0x4000`, `0` librerías prohibidas (Moonshine/ONNX/Sherpa/Whisper), actualización en sitio `12L → 12M` sin crashes.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-PEONES-G-CANDIDATO.apk` en **Redmi Note 10 Pro** y **Samsung Galaxy A12 (3 GB)**; validar latencia percibida en peones cortos (`"a cuatro"`, `"e tres"`, `"e cuatro"`, `"c cinco"`, `"h cuatro"`), columna g (`"ge cuatro"`, `"je cuatro"`, `"ge por efe seis"`, `"alfil ge cinco"`, `"dama ge cuatro"`, `"torre ge uno"`, `"caballo ge tres"`), respuesta breve `"Repite."` ante frases no entendidas y cabecera `(AUT-12M)` en el TXT exportado.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
