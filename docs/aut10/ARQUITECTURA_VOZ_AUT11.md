# Arquitectura de Voz Avanzada — AUT-CHESSVOICE-11 (Tecnología Chess Voice)

> **Estado:** Especificación arquitectónica preparada en AUT-CHESSVOICE-10.
> No añade dependencias pesadas todavía ni altera el APK candidato `Reyes del Ajedrez v1.2`.

---

## 1. Objetivos de AUT-CHESSVOICE-11

Evolucionar la tecnología **Chess Voice** dentro de **Reyes del Ajedrez** para ofrecer un entrenamiento manos libres de nivel profesional 100% offline en español:

1. Reconocimiento especializado en ajedrez en español con altísima precisión en las **64 casillas** (`a1..h8`).
2. Resolución específica de letras fonéticamente difíciles en español: **hache (`h`)**, **efe (`f`)**, **be (`b`)**, **de (`d`)**, **ce (`c`)**, **ge (`g`)**, **e (`e`)**, **a (`a`)**.
3. **Gramática dinámica basada en jugadas legales** de la posición real del tablero.
4. **Confirmación hablada dual:** confirmación breve de la jugada del usuario + anuncio claro posterior de la jugada del rival.
5. **Aprendizaje local privado** a partir de correcciones confirmadas por el usuario (sin enviar audio a servidores).
6. Comandos de control completos: **`retrocede`**, **`corrige`**, **`adelanta`**, **`repite`**, **`pausa`** y **`continúa`**, restaurando fielmente tablero, historial, `engineByPly` y relojes.
7. **Prevención estricta de auto-escucha** (que la app nunca reconozca su propia síntesis de voz).
8. Evaluación y futura selección entre **cinco voces neuronales naturales 100% offline** (Piper / Sherpa-ONNX).

---

## 2. Arquitectura por capas propuesta (compatible con `:core-voice` actual)

```mermaid
flowchart TD
    MIC["Micrófono Android (AudioRecord 16 kHz mono)"] --> ECHO["EchoGate + AudioFocus + Estado TTS"]
    ECHO -->|"Bloqueado durante TTS + cooldown adaptativo"| ASR["Motor ASR Offline (Vosk con Gramática Dinámica / Whisper-tiny opcional)"]
    ASR --> LEX["Normalizador Fonético Español + Aprendizaje Local (SQLite/JSON)"]
    LEX --> PARSER["SpanishChessVoiceParser v2 (Jugadas Legales + Comandos)"]
    PARSER -->|"Jugada única legal"| EXEC["ChessVoiceController: Aplica jugada + Confirma por voz"]
    PARSER -->|"Ambigua / Baja confianza"| CLARIFY["Pide aclaración hablada sin ejecutar jugada ilegal"]
    PARSER -->|"Comando control"| CMD["retrocede / corrige / adelanta / repite / pausa / continúa"]
    EXEC --> ENGINE["Motor Híbrido (Rodent IV / Stockfish 16)"]
    ENGINE --> TTS["Motor TTS (Android TTS actual -> Piper / Sherpa-ONNX 5 voces)"]
    TTS -->|"Señal onSpeechStart / onSpeechDone"| ECHO
```

### Contratos actuales preservados (compatibilidad directa)
- [VoiceContract.kt](file:///E:/Proyectos/ChessVoice-AUT09/core-voice/src/main/kotlin/com/chessvoice/core/voice/VoiceContract.kt): `VoiceInputMode`, `VoicePipelineState` (`IDLE`, `SPEAKING_TTS`, `ECHO_GUARD_COOLDOWN`, `LISTENING_USER`), `VoiceMoveParseResult` (`Matched`, `Ambiguous`, `Unrecognized`) y `OfflineVoiceController`.
- En AUT-CHESSVOICE-11 se añadirán interfaces puras en `:core-voice` sin romper las actuales:
  - `DynamicChessGrammarBuilder.buildGrammarJson(legalMoves: List<Move>, board: ChessBoard): String`
  - `UserVoiceCorrectionStore` (persistencia local de pares `transcripción_errónea -> jugada/casilla_confirmada`)
  - `NeuralTtsBackend` (interfaz intercambiable entre Android TTS y Sherpa-ONNX / Piper).

---

## 3. Reconocimiento de las 64 casillas, letras difíciles y gramática dinámica

### 3.1 Problema real en ASR genérico español
En Vosk genérico (`vosk-model-small-es`), el decodificador confunde frecuentemente:
- **`hache` (`h`)** con *"hace"*, *"ache"*, *"a"*, *"ocho"*, *"hacia"*, *"he"*.
- **`efe` (`f`)** con *"ese"*, *"e"*, *"fe"*, *"en"*, *"jefe"*.
- **`be` (`b`)** con *"ve"*, *"de"*, *"pe"*, *"me"*, *"bien"*.
- **`ce` (`c`) / `de` (`d`) / `ge` (`g`)** con sílabas cortas o artículos (*"se"*, *"del"*, *"que"*).

### 3.2 Solución combinada de 3 capas (sin cambiar de modelo base inicialmente)
1. **Gramática dinámica restringida por turno (`Recognizer(model, 16000f, grammarJson)`):**
   - Vosk soporta nativamente pasar una lista JSON de frases válidas al `Recognizer` en tiempo real (< 2 ms por turno).
   - En cada turno del usuario, `DynamicChessGrammarBuilder` genera únicamente:
     - Los nombres de piezas legales en esa posición (`peón`, `caballo`, `alfil`, `torre`, `dama`, `reina`, `rey`).
     - Únicamente las **casillas de origen y destino presentes en `board.legalMoves()`** (con sus variantes fonéticas explícitas en español: `"hache cuatro"`, `"ache cuatro"`, `"efe tres"`, `"be cinco"`, `"be larga cinco"`, `"e cuatro"`, `"de cinco"`, etc.).
     - Frases de captura (`por`, `captura`, `toma`, `en`), enroques legales (`enroque corto`, `enroque largo`), coronaciones legales (`corona dama`, `promociona a caballo`) y los comandos de control (`retrocede`, `corrige`, `adelanta`, `repite`, `pausa`, `continúa`, `[unk]`).
   - **Impacto esperado:** Reducir el vocabulario activo de ~50,000 palabras españolas a ~40–90 tokens legales por turno multiplica drásticamente la precisión sobre `h`, `f`, `b`, `c`, `d`, `g` sin aumentar el tamaño del APK.
2. **Entrenador de calibración de las 64 casillas (opcional en Ajustes):**
   - Sesión guiada de 2 minutos donde el usuario pronuncia las 8 columnas (`a`..`h` + *"hache"*, *"efe"*, *"be"*) y los 8 números (`1`..`8`).
   - Guarda un mapa fonético personal (`user_voice_profile.json`) con las transcripciones reales del micrófono del usuario.
3. **Aprendizaje local a partir de correcciones confirmadas (`UserVoiceCorrectionStore`):**
   - Cuando el usuario dice *"corrige"* o toca una casilla inmediatamente tras un reconocimiento fallido (`Unrecognized` o `Ambiguous`), la app registra `(rawTranscript, normalizedTokens -> targetSquare/targetPiece)` localmente.
   - Tras `>= 2` confirmaciones consistentes, el normalizador prioriza automáticamente ese mapeo personal (100% offline, borrable desde Ajustes, nunca genera jugadas ilegales).

---

## 4. Flujo hablado dual y máquina de estados de comandos

### 4.1 Confirmación hablada dual (configurable en Ajustes)
1. Usuario dicta: *"Caballo efe tres"*.
2. **Confirmación inmediata de mi jugada:** *"Caballo a efe tres"* (tono breve, opcionalmente abreviado).
3. El motor calcula su respuesta (Rodent IV o Stockfish 16).
4. **Anuncio posterior de la jugada del rival:** *"Mateo juega caballo a ce seis"* (con pausa configurable de `300–600 ms` entre confirmación y respuesta si la respuesta vino del libro de aperturas instantáneo).

### 4.2 Comandos de control con integridad de estado
| Comando | Alias aceptados | Acción exacta sobre estado |
|---|---|---|
| **`retrocede`** | *deshacer, atrás, vuelve* | Retrocede al turno anterior del usuario restaurando tablero, historial SAN/UCI, `engineByPly`, relojes (snapshot por jugada) y anuncia la última posición activa. Guarda la rama deshecha en pila `redoStack` para permitir `adelanta`. |
| **`corrige`** | *me equivoqué, cambia la jugada* | Cancela inmediatamente el cálculo en curso del motor si aún piensa (`engineJob?.cancel()`), deshace solo la última jugada del usuario (restaurando reloj) y reabre escucha inmediatamente para dictar la jugada correcta. |
| **`adelanta`** | *rehacer, siguiente* | Reaplica la jugada guardada en `redoStack` (si existe), restaurando tablero, historial y reloj. |
| **`repite`** | *repite la jugada, qué jugó* | Repite en voz alta la última jugada del rival (o el estado actual si es inicio de partida). |
| **`pausa`** | *detener escucha, silencio* | Pausa el modo de escucha continua y detiene el reloj si el modo de entrenamiento lo permite, confirmando *"Escucha en pausa"*. |
| **`continúa`** | *reanuda, sigue* | Reactiva escucha continua y reloj, anunciando brevemente a quién le toca mover. |

---

## 5. Prevención robusta de auto-escucha (Anti-Eco)

Para garantizar que la app **nunca escuche su propia voz**:
1. **Aislamiento estricto por ciclo de vida (`VoicePipelineState`):**
   - Antes de emitir cualquier locución TTS (`speakMoveAndSuspendAsr`), detener/pausar `SpeechService` (`AudioRecord`) y cambiar estado a `SPEAKING_TTS`.
2. **Cooldown adaptativo post-locución (`ECHO_GUARD_COOLDOWN`):**
   - Tras `UtteranceProgressListener.onDone` (o fin de `AudioTrack` en Piper/Sherpa-ONNX), esperar un margen configurable (`350–600 ms` por altavoz, `150 ms` con auriculares detectados vía `AudioManager.getDevices`) antes de volver a `LISTENING_USER`.
3. **Descarte de búfer residual + `AcousticEchoCanceler`:**
   - Vaciar el búfer de audio y resetear el `Recognizer` de Vosk justo al reactivar escucha, además de adjuntar `android.media.audiofx.AcousticEchoCanceler` cuando el hardware lo soporte.
4. **Filtro anti-repetición de la propia locución:**
   - Comparar cualquier transcripción recibida en los primeros `1,200 ms` post-TTS contra el texto recién pronunciado; si coincide con la jugada que acaba de anunciar la máquina, descartarla silenciosamente.

---

## 6. Evaluación técnica planificada: 5 voces neuronales offline (Piper / Sherpa-ONNX / Whisper)

> **Decisión para v1.2:** No se añade todavía ONNX Runtime ni modelos neuronales de voz para mantener el APK ligero (~124 MiB) y sin riesgo de regresión.

| Tecnología | Rol evaluado | Licencia | Tamaño estimado | Estrategia recomendada para AUT-CHESSVOICE-11 |
|---|---|---|---|---|
| **Piper TTS vía Sherpa-ONNX** | **5 voces neuronales naturales en español offline** (`es_ES` y `es_MX`, p. ej. *Sharvard*, *Davefx*, *Carlfm*, *Ald*, *Claude* — verificando licencia de cada voz) | Apache 2.0 (Sherpa-ONNX) + MIT/CC (Piper) | Runtime `~12–18 MiB` + `~15–25 MiB` por voz `.onnx` | **Descargar voces bajo demanda** desde GitHub Releases / paquete opcional (con verificación SHA-256), dejando 1 voz ligera o Android TTS como base para no engordar el APK principal en +100 MiB. |
| **Vosk + Gramática Dinámica** | ASR principal 100% offline en español | Apache 2.0 | Ya integrado (`~42 MiB`) | **Primera prioridad en AUT-11:** máxima mejora de precisión con `0 MiB` extra de APK. |
| **Whisper Tiny/Base (whisper.cpp / Sherpa-ONNX)** | Alternativa ASR secundaria para calibración o dispositivos potentes | MIT | `~40–75 MiB` (cuantizado q5/int8) | Evaluar en laboratorio de AUT-11 frente a Vosk+Gramática en latencia móvil (`< 300 ms` vs `500–1200 ms`) y consumo de batería antes de decidir su inclusión. |

---

## 7. Diseño futuro de distribución por ABI sin romper el actualizador (`GianCL/ChessVoice`)

El actualizador `GitHubReleaseUpdater` actual lee `update-manifest.json` con `apkAssetName`, `apkSha256`, `apkSizeBytes`. Para migrar en el futuro (v1.3+) a APKs divididos por ABI (`arm64-v8a` ~85 MiB, `armeabi-v7a` ~83 MiB) **sin romper instalaciones antiguas de v1.0 / v1.1 / v1.2**:
- Mantener los campos clásicos (`apkAssetName`, `apkSha256`, `apkSizeBytes`) apuntando al APK universal (retrocompatibilidad 100% con v1.0–v1.2).
- Añadir un bloque opcional `"abiAssets": { "arm64-v8a": { "apkAssetName": ..., "apkSha256": ..., "apkSizeBytes": ... }, "armeabi-v7a": { ... } }` que las versiones nuevas leerán primero según `Build.SUPPORTED_ABIS[0]`, ahorrando ~40 MiB de descarga OTA a cada usuario sin romper clientes anteriores.
