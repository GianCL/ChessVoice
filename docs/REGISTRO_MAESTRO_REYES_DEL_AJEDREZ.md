# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-22** · Fase activa: **AUT-CHESSVOICE-12J (Vosk único, corrección N-best y pulido UI)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12H | `E:\Proyectos\ChessVoice-AUT12H` (`a62186e`, `release/reyes-del-ajedrez-1.2-voice-adaptativa`) | VERIFICADO (intacto) |
| Worktree AUT-12I | `E:\Proyectos\ChessVoice-AUT12I` (`31e45a2`, `release/reyes-del-ajedrez-1.2-laboratorio-voz`) | VERIFICADO (intacto, base histórica experimental) |
| **Worktree AUT-12J** | **`E:\Proyectos\ChessVoice-AUT12J`** (`release/reyes-del-ajedrez-1.2-voice-vosk-pulida`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`SHA-256: 4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| ABIs distribuidas | `arm64-v8a` (16 KiB OK, **5/5** `.so`) + `armeabi-v7a` | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin ligero/humanizado (19 personalidades) | VERIFICADO (`0` cambios en AUT-12J) |

---

## 2. Arquitectura de voz definitiva (AUT-12J)

| Motor | Estado | Licencia | Peso | Notas |
|---|---|---|---|---|
| **Vosk Small ES 0.42** | **Único motor ASR offline** | Apache 2.0 | ~39 MB ZIP (incluido) | Gramática cerrada FST, N-best, reset `0 ms`, `6–9 ms` en teléfono real |
| Moonshine Tiny / Small + ONNX Runtime | **Retirados en AUT-12J** | — | **−15.70 MiB** ahorrados | Descartados tras pruebas físicas reales (mayor demora). Preferencias previas migran automáticamente a `vosk_small_es` |

**Umbrales de seguridad intactos:** `DIRECT_MODE` conserva `0.55f / gap 0.15f`. No se utiliza Stockfish para adivinar intención del usuario.

---

## 3. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-NATURAL-CANDIDATO.apk` | AUT-12F | 123.12 | (en informe 12F) | Voz directa breve, `Nueva partida`, `Ver/Ocultar posición`, FGS mic |
| `ReyesDelAjedrez-1.2-VOZ-INTELIGENTE-R2-CANDIDATO.apk` | AUT-12G | 123.13 | (en informe 12G) | 7 correcciones pantalla apagada + capturas naturales |
| `ReyesDelAjedrez-1.2-VOZ-ADAPTATIVA-CANDIDATO.apk` | AUT-12H | 123.14 | (en informe 12H) | VAD vocal corta, inteligencia contextual, permisos adaptativos |
| `ReyesDelAjedrez-1.2-LABORATORIO-VOZ-CANDIDATO.apk` | AUT-12I | 138.87 | `473eb8c931823bf8…` | Benchmark experimental Moonshine vs Vosk + trazas TXT |
| **`ReyesDelAjedrez-1.2-VOZ-VOSK-PULIDA-CANDIDATO.apk`** | **AUT-12J** | **123.17** | **`f3651a1d9b290e6b…`** | **Sin Moonshine/ONNX (−15.70 MiB), N-best agregado, certeza alta `>= 0.92f` protegida, `«repite jugada»`, UI sin solapamiento, arranque −42.5 %** |

---

## 4. Correcciones verificadas en AUT-12J

1. **Limpieza completa de Moonshine/ONNX/WorkManager/Room:** eliminados `ai.moonshine:moonshine-voice:0.1.6`, `MoonshineVoiceEngineAdapter.kt`, `VadPcmSegmentCaptureEngine.kt`, `Aut12iVoiceLabInstrumentedTest.kt` y reglas ProGuard/R8 asociadas. **`FORBIDDEN_FOUND: []`**.
2. **Desambiguación segura en certeza alta:** `NaturalChessIntentResolver.isHighConfidenceUniqueMatch` (`>= 0.92f`, `gap >= 0.16f`) impide que una preferencia aprendida previa degrade `"de cuatro" = 1.00` a ambigua, manteniendo intacta la regresión AUT-12D (`"ce tres" = 0.90f` con preferencia 2× sigue pidiendo confirmación).
3. **Agregación real N-best:** `SpanishChessVoiceParser.aggregateMoveConfidenceMass` suma variantes fonéticas equivalentes (`"e tres" 0.34 + "eh tres" 0.32 = 0.66 → e2e3`; `"e cuatro" + "eh cuatro" → e2e4`), ignorando fragmentos incompletos (`"tres"` `0.34`) y conservando confirmación ante empates reales (`"de cuatro" 0.48` vs `"e cuatro" 0.45`).
4. **Sinónimo `«repite jugada»`:** añadido en `detectVoiceCommand` y en ambas gramáticas de Vosk (compacta y completa).
5. **UI pulida (`VoiceLabScreen.kt`):** corregido el solapamiento `"Ambigua9 ms"` con `Arrangement.spacedBy(8.dp)`, `Modifier.weight(1f)`, `maxLines = 1` y `TextOverflow.Ellipsis`.
6. **Rendimiento y actualización:** arranque frío Release reducido de **`1693 ms` → `974 ms` (`−42.5 %`)**; actualización encima `AUT-12I → AUT-12J` verificada sin crashes.

---

## 5. Pendientes explícitos

- **PENDIENTE (prueba física):** validar `ReyesDelAjedrez-1.2-VOZ-VOSK-PULIDA-CANDIDATO.apk` en **Redmi Note 10 Pro** y **Samsung Galaxy A12 (3 GB)** con voz humana natural (incluyendo `"de cuatro"`, `"e tres"`, `"e cuatro"`, `"repite jugada"`, pantalla apagada y modo tablero físico).
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
