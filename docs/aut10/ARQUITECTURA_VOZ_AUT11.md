# Arquitectura de Voz Avanzada — AUT-CHESSVOICE-11 (Tecnología Chess Voice)

> **Estado:** Especificación arquitectónica preparada en AUT-CHESSVOICE-10 y **actualizada en AUT-CHESSVOICE-10B** con la decisión del propietario sobre el motor neuronal prioritario (**Supertonic 3**, voz **Sarah** → asistente comercial **Reina**).
> No añade dependencias pesadas ni modelos neuronales todavía, ni inicia la fase de voz en `Reyes del Ajedrez v1.2`.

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
8. Integración futura de síntesis neuronal natural 100 % offline con **Supertonic 3** como motor candidato prioritario (voz femenina **Sarah**, nombre comercial de la asistente **Reina**, español latinoamericano) en paquete descargable opcional con respaldo de Android TTS, evaluando además Piper / Sherpa-ONNX como alternativa de contingencia.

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
    EXEC --> ENGINE["Motor Híbrido (Rodent IV / Stockfish 19)"]
    ENGINE --> TTS["Motor TTS (Android TTS actual -> Supertonic 3 'Reina' opcional / respaldo Piper)"]
    TTS -->|"Señal onSpeechStart / onSpeechDone"| ECHO
```

### Contratos actuales preservados (compatibilidad directa)
- [VoiceContract.kt](file:///E:/Proyectos/ChessVoice-AUT09/core-voice/src/main/kotlin/com/chessvoice/core/voice/VoiceContract.kt): `VoiceInputMode`, `VoicePipelineState` (`IDLE`, `SPEAKING_TTS`, `ECHO_GUARD_COOLDOWN`, `LISTENING_USER`), `VoiceMoveParseResult` (`Matched`, `Ambiguous`, `Unrecognized`) y `OfflineVoiceController`.
- En AUT-CHESSVOICE-11 se añadirán interfaces puras en `:core-voice` sin romper las actuales:
  - `DynamicChessGrammarBuilder.buildGrammarJson(legalMoves: List<Move>, board: ChessBoard): String`
  - `UserVoiceCorrectionStore` (persistencia local de pares `transcripción_errónea -> jugada/casilla_confirmada`)
  - `NeuralTtsBackend` (interfaz intercambiable entre Android TTS como respaldo, **Supertonic 3 / Reina** como motor neuronal prioritario descargable, y Piper/Sherpa-ONNX como contingencia).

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
3. El motor calcula su respuesta (Rodent IV o Stockfish 19).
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

## 6. Decisión oficial de voz neuronal offline: Supertonic 3 · Asistente «Reina» (voz Sarah)

> **Decisión registrada del propietario (AUT-CHESSVOICE-10B):** No se integra todavía ningún modelo neuronal ni se inicia la fase de voz en `v1.2`. Esta sección fija la arquitectura, verificaciones obligatorias previas y gestión de riesgos para AUT-CHESSVOICE-11.

### 6.1 Configuración objetivo aprobada por el propietario

| Parámetro | Decisión oficial |
|---|---|
| **Motor neuronal candidato prioritario** | **Supertonic 3** (inferencia ONNX 100 % local en Android) |
| **Voz femenina seleccionada** | **Sarah** (en demostración oficial de Supertonic) |
| **Nombre comercial de la asistente** | **Reina** (*asistente de voz de Reyes del Ajedrez*) |
| **Idioma preferido** | **Español latinoamericano** (`es-419` / pronunciación natural de casillas y jugadas) |
| **Conectividad y coste** | **100 % offline** tras descarga opcional · **sin APIs de pago** ni suscripciones |
| **Motor de respaldo obligatorio** | **Android TTS local actual** (activo por defecto si el usuario no descarga el paquete neuronal o en dispositivos de baja RAM) |

### 6.2 Verificación obligatoria de correspondencia «Sarah» ↔ archivo de perfil femenino

Antes de integrar el modelo en AUT-CHESSVOICE-11, es obligatorio verificar experimentalmente la correspondencia exacta entre la voz etiquetada **Sarah** en la demostración oficial de Supertonic y su archivo de estilo JSON:

1. En la distribución pública de perfiles de Supertonic (`voice_styles/F1.json` .. `F5.json`), el mapeo documentado de voces femeninas corresponde a: `F1.json` = *Sarah* (voz femenina serena y estable), `F2.json` = *Lily*, `F3.json` = *Jessica*, `F4.json` = *Olivia*, `F5.json` = *Emily*.
2. **Gate obligatorio pre-integración:** Antes de empaquetar el perfil de **Reina**, sintetizar muestras en español latinoamericano (*«Caballo a efe tres»*, *«Alfil por ce cuatro, jaque»*, *«Enroque corto»*, *«Hache cinco»*) usando el archivo candidato (`F1.json`) y compararlas auditivamente y por checksum SHA-256 contra la demostración oficial de *Sarah*, descartando cualquier divergencia de índice entre versiones (`supertonic` / `supertonic-2` / `supertonic-3`).
3. Verificar igualmente que la pronunciación en español latinoamericano de letras críticas (`hache`, `efe`, `be`, `ce`, `ge`, `de`) y números (`1..8`) resulte natural sin acento anglosajón forzado; si requiere normalización fonética de entrada (p. ej. `"efe tres"` en lugar de `"f3"`), aplicarla en el adaptador de `Reina`.

### 6.3 Evaluación comparativa obligatoria de variantes FP32, FP16 e INT8

Antes de fijar el paquete descargable definitivo de **Reina**, se evaluarán de forma controlada las variantes de precisión disponibles (**FP32**, **FP16** e **INT8**):

| Criterio de evaluación | Qué se comprobará en laboratorio Android (emulador + teléfono físico) |
|---|---|
| **Procedencia y autenticidad** | Verificar origen oficial de los pesos ONNX (`Supertone/supertonic-3` / artefactos derivados auditables) y fijar hashes SHA-256 inmutables. Evitar conversiones comunitarias sin receta reproducible. |
| **Licencia OpenRAIL-M** | Auditar las cláusulas de uso responsable de **OpenRAIL-M** aplicables a pesos de Supertonic (atribución, restricciones de uso prohibido, compatibilidad con distribución gratuita en GitHub Releases y futura publicación en Google Play Store). Incluir copia literal de la licencia en `LICENSES/`. |
| **Calidad acústica (español LATAM)** | Comparación ciega A/B de claridad en casillas, prosodia natural y ausencia de artefactos metálicos o silencios recortados entre FP32, FP16 e INT8. |
| **Consumo de RAM y almacenamiento** | Medición real de PSS/RSS en Android (con Stockfish 19 y Rodent IV ya en el dispositivo; presupuesto objetivo `< 200–250 MiB` extra en pico durante síntesis y liberación en inactividad). |
| **Velocidad / RTF (Real-Time Factor)** | Tiempo hasta el primer audio (`TTFA`) objetivo `< 300–500 ms` en gama media ARM64 (`RTF < 0.35`) para no retrasar el ritmo de juego con tablero físico. |

### 6.4 Estrategia de distribución: paquete neuronal descargable opcional

Para **no engordar innecesariamente el APK principal** de Reyes del Ajedrez y mantener instalaciones rápidas:

- El APK base mantiene **Android TTS** como respaldo inmediato sin descargas obligatorias.
- Desde **Ajustes → Voz de Reina (Supertonic 3)**, el usuario podrá descargar voluntariamente el **paquete neuronal opcional** (pesos ONNX + vocabulario/tokenizer + perfil verificado de *Sarah/Reina*):
  - **Descarga HTTPS** desde release/artefacto público gratuito (GitHub Releases o mirror abierto gratuito sin coste).
  - **Verificación criptográfica SHA-256** antes de activar el paquete (descartando descargas corruptas o manipuladas).
  - **Persistencia local en `filesDir/voice/reina/`**, sobreviviendo intacta a actualizaciones OTA de la app (`v1.2 -> v1.3 -> ...`) y con opción explícita de eliminar el paquete para liberar espacio.
  - **Conmutación segura:** Si el paquete no está instalado, falla la verificación o el dispositivo sufre presión extrema de memoria, `NeuralTtsBackend` vuelve automáticamente al **Android TTS actual** informando claramente al usuario.

### 6.5 Riesgos del repositorio archivado (`supertone-oss-archive`) y plan de mantenimiento

La investigación técnica confirmó que la organización oficial de código abierto de Supertonic fue movida/marcada en estado de archivo (`supertone-oss-archive` / repositorio sin mantenimiento activo garantizado). Se registran explícitamente los riesgos y sus mitigaciones:

1. **Riesgo de abandono upstream y compatibilidad con ONNX Runtime futuro:**
   - *Riesgo:* Sin parches oficiales si futuras versiones de `onnxruntime-android` cambian operadores o deprecaciones de opset.
   - *Mitigación:* Congelar una versión probada y auditable de `onnxruntime-android` (con alineación ELF de 16 KiB verificada en `arm64-v8a`), archivar localmente las recetas de exportación/cuantización y mantener pruebas de regresión de audio automatizadas en CI/local.
2. **Riesgo de disponibilidad de descargas de pesos en terceros:**
   - *Riesgo:* Si un repositorio archivado desaparece o cambia URLs en Hugging Face, nuevas instalaciones no podrían descargar el paquete.
   - *Mitigación:* Alojar el paquete opcional verificado (respetando íntegramente las condiciones de atribución y licencia **OpenRAIL-M**) en un canal de distribución propio verificable por SHA-256 (por ejemplo, GitHub Releases dedicado a paquetes de voz gratuitos) y conservar copia de respaldo verificada.
3. **Riesgo de calidad en español latinoamericano o consumo elevado en gama baja / ARMv7:**
   - *Riesgo:* Posible degradación prosódica o latencia excesiva en teléfonos antiguos de 32 bits (`armeabi-v7a`) o 2–3 GB de RAM.
   - *Mitigación:* Mantener **Android TTS** como respaldo permanente y conservar la interfaz `NeuralTtsBackend` desacoplada para habilitar **Piper TTS vía Sherpa-ONNX** (Apache 2.0 / MIT, modelos ligeros `15–25 MiB` en `es_MX` / `es_ES`) como alternativa secundaria gratuita si Supertonic 3 no cumple las métricas de calidad, licencia o rendimiento en gama media/baja.

### 6.6 Resumen de tecnologías de voz planificadas para AUT-CHESSVOICE-11

| Tecnología | Rol planificado | Licencia | Estrategia para AUT-CHESSVOICE-11 |
|---|---|---|---|
| **Supertonic 3 (voz Sarah → «Reina»)** | **TTS neuronal prioritario en español latinoamericano** | **OpenRAIL-M** (revisar cláusulas antes de distribuir) | **Paquete descargable opcional** con SHA-256 y persistencia local; verificar mapeo *Sarah* ↔ `F1.json` y evaluar FP32/FP16/INT8. |
| **Android TTS local** | **TTS base y respaldo obligatorio** | Sistema Android | Siempre disponible sin descarga extra; fallback automático garantizado. |
| **Piper TTS vía Sherpa-ONNX** | **TTS neuronal alternativo / contingencia ligera** | Apache 2.0 + MIT/CC | Respaldo open-source activo si el archivo de Supertonic presenta bloqueos de licencia, español LATAM o rendimiento en gama baja. |
| **Vosk + Gramática Dinámica** | **ASR principal 100 % offline en español** | Apache 2.0 | **Primera prioridad en AUT-11:** ya integrado (`~42 MiB`), mejora drástica en las 64 casillas y letras `h/f/b` con `0 MiB` extra de APK. |
| **Whisper Tiny/Base (opcional)** | **ASR secundario de evaluación** | MIT | Evaluar solo en laboratorio frente a Vosk+Gramática en latencia móvil y batería antes de decidir su inclusión. |

---

## 7. Diseño futuro de distribución por ABI sin romper el actualizador (`GianCL/ChessVoice`)

El actualizador `GitHubReleaseUpdater` actual lee `update-manifest.json` con `apkAssetName`, `apkSha256`, `apkSizeBytes`. Para migrar en el futuro (v1.3+) a APKs divididos por ABI (`arm64-v8a` ~85 MiB, `armeabi-v7a` ~83 MiB) **sin romper instalaciones antiguas de v1.0 / v1.1 / v1.2**:
- Mantener los campos clásicos (`apkAssetName`, `apkSha256`, `apkSizeBytes`) apuntando al APK universal (retrocompatibilidad 100% con v1.0–v1.2).
- Añadir un bloque opcional `"abiAssets": { "arm64-v8a": { "apkAssetName": ..., "apkSha256": ..., "apkSizeBytes": ... }, "armeabi-v7a": { ... } }` que las versiones nuevas leerán primero según `Build.SUPPORTED_ABIS[0]`, ahorrando ~40 MiB de descarga OTA a cada usuario sin romper clientes anteriores.
