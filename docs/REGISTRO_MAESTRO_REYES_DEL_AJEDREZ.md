# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-12L (Soporte universal de notaciones habladas en español)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-12J | `E:\Proyectos\ChessVoice-AUT12J` (`f64e069`) | VERIFICADO (intacto) |
| Worktree AUT-12K | `E:\Proyectos\ChessVoice-AUT12K` (`24f75d4`) | VERIFICADO (intacto) |
| **Worktree AUT-12L** | **`E:\Proyectos\ChessVoice-AUT12L`** (`release/reyes-del-ajedrez-1.2-voice-notaciones`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`5,892 B`, `compile = 3 ms`, `reset = 0 ms`) | VERIFICADO |
| Motores de ajedrez | Stockfish 19 NNUE + Rodent IV 0.33 + Kotlin (19 personalidades) | VERIFICADO (`0` cambios en AUT-12L) |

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
| **`ReyesDelAjedrez-1.2-VOZ-NOTACIONES-CANDIDATO.apk`** | **AUT-12L** | **123.17** | **`1afbb1ac33580235…`** | **Notaciones universales (`dxc6`, `de por ce seis`, `de equis ce seis`, `peón corona caballo`, `cero cero`, desambiguación), gramática `5,892 B / 3 ms`, TXT `(AUT-12L)`** |

---

## 3. Cambios verificados en AUT-12L

1. **Fix `de por ce seis` / `de equis ce seis` / `d x c seis`:** `NaturalChessIntentResolver.tryResolveAbbreviatedPawnCapture` ya no elimina `"de"` cuando representa la columna de origen `d` (solo lo descarta como preposición antes de otra columna).
2. **Coronaciones universales:** añadido `tryResolveBarePromotion` (`"peón corona caballo"`, `"corona dama"`, `"promueve a dama"`) y ampliado `PROMO_KEYWORDS` / `SpanishChessVoice.kt` (`"promueve"`, `"promover"`, `"convierte"`, `"convertir"`, `"igual"`).
3. **Enroques y desambiguaciones:** añadidos `"cero cero"`, `"0 0"`, `"0-0"`, `"cero cero cero"`, `"0 0 0"`, `"0-0-0"`. Verificadas desambiguaciones de columna (`"caballo be de dos"`, `"caballo de be a de dos"`) y de fila (`"torre uno a e tres"`).
4. **Gramática compacta Vosk:** **`5,892 B`** (`5.75 KiB`, solo `+130 B` vs `5,762 B`), compilación **`3 ms`**, reset **`0 ms`** en Android 17.
5. **Cabecera TXT actualizada:** `(AUT-12K)` → **`(AUT-12L)`** (conservando aviso de permisos para pantalla apagada).
6. **Seguridad intacta:** `DIRECT_MODE` **`0.55f / gap 0.15f`**, `isHighConfidenceUniqueMatch` **`0.92f / 0.16f`**, consenso N-best `e3 → e2e3` e inferencia contextual `"alfil tres"` / `"alfil ce"` intactos.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.2-VOZ-NOTACIONES-CANDIDATO.apk` en **Redmi Note 10 Pro** y **Samsung Galaxy A12 (3 GB)**; validar capturas de peón (`"de por ce seis"`, `"de equis ce seis"`, `"dxc6"`, `"por ce seis"` con 1 y 2 legales), capturas de pieza, coronaciones (`"e ocho igual dama"`, `"peón corona caballo"`), enroques (`"corto"`, `"cero cero"`) y confirmar cabecera `(AUT-12L)` en TXT exportado.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases, incremento de versión ni inicio de AUT-13.
