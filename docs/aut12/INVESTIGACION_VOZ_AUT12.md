# Investigación Técnica de Reconocimiento y Síntesis de Voz Offline en Español — AUT-CHESSVOICE-12

**Proyecto:** Reyes del Ajedrez (*tecnología Chess Voice*)  
**Rama aislada:** `release/reyes-del-ajedrez-1.2-voice` (desde `e67c10b`, AUT-CHESSVOICE-11B)  
**Restricción de tamaño:** objetivo `< 250 MB` y máximo previsto `300 MB` para la app completa (APK actual: `133.45 MiB`).

---

## 1. Comparativa de Motores ASR Offline para Español Latinoamericano en Android

Basado en documentación oficial de AlphaCephei/Vosk, Sherpa-ONNX (k2-fsa), OpenAI Whisper y Android `SpeechRecognizer`:

| Motor / Estrategia | Licencia | Tamaño Modelo | RAM en Android | Latencia (Streaming) | Precisión Español LatAm en Ajedrez | Consumo Energético | Decisión AUT-12 |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| **Vosk `vosk-model-small-es-0.42` + Gramática Dinámica + N-Best** *(ya integrado)* | **Apache 2.0** | **~39 MB** *(+0 B extra en APK!)* | **50–100 MB** | **~50–150 ms** *(streaming nativo real)* | **Muy alta con gramática legal dinámica (`setGrammar`) + `setMaxAlternatives(5)` + `[unk]` + aprendizaje local** *(WER genérico 11–16 % cae drásticamente al reducir el vocabulario de 50,000 a ~60–150 frases legales por turno)* | **Muy bajo** (TDNN Kaldi CPU ligero) | **ELEGIDO como motor principal AUT-12** |
| **Sherpa-ONNX + Whisper Tiny / Base (int8)** | Apache 2.0 + MIT | 75–142 MB *(+16 MB ORT)* | 150–450 MB | 450–1,400 ms *(ventanas no streaming)* | Muy alta en lenguaje libre; pero **no admite gramática legal dinámica por turno** y alucina letras sueltas (`h3`, `c4`) sin contexto restringido | Medio-Alto (Transformer Encoder-Decoder) | Pospuesto como opción futura descargable si algún usuario requiere dictado libre |
| **Sherpa-ONNX Transducer / Paraformer ES** | Apache 2.0 | 60–110 MB | 120–240 MB | 120–280 ms | Buena en español general; menor soporte maduro de gramática dinámica instantánea por posición frente a Vosk Kaldi | Medio | Pospuesto; no supera hoy a Vosk + gramática legal en comandos cortos de ajedrez |
| **Android `SpeechRecognizer` (`EXTRA_PREFER_OFFLINE`)** | Sistema Android | 0 MB | Sistema | 250–700 ms | Variable según paquete offline instalado por OEM/Google; sin gramática de ajedrez | Bajo | **Conservado únicamente como respaldo automático** |

### Hallazgos clave de la API oficial de Vosk (`com.alphacep:vosk-android`)
1. **`Recognizer(model, 16000.0f, grammarJson)` y `setGrammar(json)`:** los modelos pequeños con grafo *lookahead* (como nuestro `vosk-model-small-es-0.42`) soportan gramática dinámica en tiempo real (`< 2 ms` de construcción por turno).
2. **Token obligatorio `"[unk]"`:** si se omite `"[unk]"`, Vosk fuerza cualquier ruido o frase fuera de vocabulario hacia la jugada legal más parecida (provocando falsas activaciones peligrosas). Incluir `"[unk]"` permite rechazar ruido limpiamente.
3. **`setMaxAlternatives(5)`:** habilita la lista N-best `alternatives: [{confidence, text}]` en JSON, permitiendo detectar empates fonéticos (`hache tres` vs `a ce tres`, `efe tres` vs `de tres` / `e tres`, `ce` vs `ese`, `be` vs `ve`, `ge` vs `jota`) y **pedir confirmación al jugador en lugar de ejecutar silenciosamente otra jugada solo porque sea legal**.

---

## 2. Evaluación de Preparación para la Asistente Neuronal «Reina» (Supertonic 3 · voz Sarah)

Verificado contra las fuentes oficiales de Supertone (`Supertone/supertonic-3` en Hugging Face y repositorio archivado `supertone-oss-archive/supertonic`):
- **Motor:** Supertonic 3 (inferencia 100 % offline por CPU con **ONNX Runtime**, soporte oficial de 31 idiomas incluido **español `es`**, voz femenina preset **Sarah**).
- **Licencia:** **OpenRAIL-M** (uso gratuito local con restricciones éticas estándar; requiere incluir texto de licencia OpenRAIL-M y verificación de redistribución antes de empaquetar pesos).
- **Riesgos documentados:** repositorio GitHub archivado (`supertone-oss-archive/supertonic`) y tamaño de pesos + ONNX Runtime (`~50–65 MB` en paquete descargable opcional).
- **Decisión AUT-12 (Sección 7):** **NO se integra todavía el modelo pesado en el APK.** Se implementa la arquitectura desacoplada **`ChessVoiceSynthesizer`** con:
  1. `AndroidSystemTtsSynthesizer` (activo hoy, prioridad español latinoamericano `es-419` / `es-MX` / `es-US` / `es-CO` / `es-ES` offline, cola segura `QUEUE_ADD` para confirmación dual).
  2. `ReinaVoiceSynthesizerAdapter` (contrato y configuración listos para conectar el paquete descargable opcional Supertonic 3 / Sarah en AUT-13, con respaldo automático transparente a Android TTS si el paquete no está descargado o falla).

---

## 3. Presupuesto de Tamaño Verificado

- **APK actual (`v1.2 Calibrado`):** `133.45 MiB` (incluye Stockfish 19 + Rodent IV + `vosk-model-small-es-0.42` + 19 personalidades).
- **Impacto de AUT-CHESSVOICE-12 (gramática dinámica, N-best, aprendizaje local, 10 comandos, modo a ciegas, contrato Reina):** **`< 0.1 MiB`** (`~133.5 MiB` total — **0 MB de modelos pesados añadidos**).
- **Margen disponible bajo objetivo `250 MB`:** **`~116 MiB`** reservados para futuros paquetes opcionales descargables (Reina / Supertonic 3 `~50–60 MiB` y opcionalmente Maia-2 MIT `~56 MiB`, manteniéndose dentro de `250 MB` y muy por debajo de `300 MB`).
