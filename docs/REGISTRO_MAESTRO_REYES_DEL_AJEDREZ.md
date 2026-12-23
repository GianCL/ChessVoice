# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12K (Inferencia contextual por restricciones + fix `e3 → c2c3`)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12I | `E:\Proyectos\ChessVoice-AUT12I` (`31e45a2`) | VERIFICADO (intacto, base histórica experimental) |
| Worktree AUT-12J | `E:\Proyectos\ChessVoice-AUT12J` (`f64e069`, `release/reyes-del-ajedrez-1.2-voice-vosk-pulida`) | VERIFICADO (intacto) |
| **Worktree AUT-12K** | **`E:\Proyectos\ChessVoice-AUT12K`** (`release/reyes-del-ajedrez-1.2-voice-contextual-inteligente`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`3–5 ms` en M2101K6G; sin Moonshine/ONNX) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12K) |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.2-VOZ-NATURAL-CANDIDATO.apk` | AUT-12F | 123.12 | (en informe 12F) | Voz directa breve, `Nueva partida`, `Ver/Ocultar posición`, FGS mic |
| `ReyesDelAjedrez-1.2-VOZ-INTELIGENTE-R2-CANDIDATO.apk` | AUT-12G | 123.13 | (en informe 12G) | 7 correcciones pantalla apagada + capturas naturales |
| `ReyesDelAjedrez-1.2-VOZ-ADAPTATIVA-CANDIDATO.apk` | AUT-12H | 123.14 | (en informe 12H) | VAD vocal corta, inteligencia contextual, permisos adaptativos |
| `ReyesDelAjedrez-1.2-LABORATORIO-VOZ-CANDIDATO.apk` | AUT-12I | 138.87 | `473eb8c931823bf8…` | Benchmark experimental Moonshine vs Vosk + trazas TXT |
| `ReyesDelAjedrez-1.2-VOZ-VOSK-PULIDA-CANDIDATO.apk` | AUT-12J | 123.17 | `f3651a1d9b290e6b…` | Sin Moonshine/ONNX (−15.70 MiB), `«repite jugada»`, UI sin solapamiento |
| **`ReyesDelAjedrez-1.2-VOZ-CONTEXTUAL-CANDIDATO.apk`** | **AUT-12K** | **123.17** | **`e5d5b96146cb2d5c…`** | **Fix real `e3 → c2c3` (consenso N-best antes del aprendiz), inferencia determinista `<pieza> <fila/columna>`, cabecera TXT `(AUT-12K)` + aviso permisos** |

---

## 3. Correcciones verificadas en AUT-12K

1. **Causa raíz exacta y fix definitivo `e3 → c2c3`:** cuando `top` era el fragmento parcial **`"tres"` (`0.35`)** (`Unrecognized`), `SpanishChessVoiceParser.parseWithAlternatives` ejecutaba `learner.applyLearnedCorrection` sobre `"tres"` / `"e tres"` **antes** de agregar la masa N-best. Al mover el consenso literal `aggregateMoveConfidenceMass` (`>= 0.55f`, `gap >= 0.15f`, `>= 2` variantes concordantes) al paso **`1b)`** previo al aprendiz, **`"tres"=0.35, "e tres"=0.34, "eh tres"=0.31`** resuelve siempre **`e2e3` (`0.65`)** y **`"cuatro"=0.39, "e cuatro"=0.33, "eh cuatro"=0.28`** resuelve **`e2e4` (`0.61`)**.
2. **Inferencia contextual determinista por restricciones (`NaturalChessIntentResolver.tryResolveConstrainedPartialMove`):** sin LLM ni Stockfish. Resuelve `<pieza> <fila>` (`"alfil tres"`) y `<pieza> <columna>` (`"alfil ce"`, con umbral reforzado `>= 0.72f` en `DIRECT_MODE`): `1` coincidencia → `Resolved`, `2+` → `Ambiguous`, `0` → `Invalid`. Palabras sueltas (`"tres"`) siguen devolviendo `Unrecognized`.
3. **Diagnóstico TXT y permisos:** cabecera actualizada de `(AUT-12I)` → **`(AUT-12K)`**, asunto de envío actualizado y aviso explícito cuando `notif=false` o `batSinRestr=false` (tanto en el `.txt` exportado como en `VoiceLabScreen.kt`).
4. **Umbrales intactos:** `DIRECT_MODE` mantiene **`0.55f / gap 0.15f`** e `isHighConfidenceUniqueMatch` mantiene **`0.92f / 0.16f`**.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-CONTEXTUAL-CANDIDATO.apk` en **Redmi Note 10 Pro (M2101K6G)** y **Samsung Galaxy A12 (3 GB)**; activar **Notificaciones** y **Batería sin restricciones** para pantalla apagada; validar `"e tres"`, `"e cuatro"`, `"de cuatro"`, `"repite jugada"` y frases parciales como `"alfil tres"`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
