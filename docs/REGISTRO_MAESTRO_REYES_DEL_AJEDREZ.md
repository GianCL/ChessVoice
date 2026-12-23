# Registro Maestro — Reyes del Ajedrez (Chess Voice)

Última actualización: **2026-12-23** · Fase activa: **AUT-CHESSVOICE-14C (30 avatares reales de dinosaurios, sin placeholders, mirando a la derecha)**

---

## 1. Línea base y ramas activas

| Elemento | Valor | Estado |
|---|---|---|
| Repositorio principal | `E:\Proyectos\ChessVoice` (`main @ 39c7cc4`) | VERIFICADO (intacto, v1.1 publicada en GitHub) |
| Worktree AUT-14 | `E:\Proyectos\ChessVoice-AUT14` (`21ace92`) | VERIFICADO (intacto) |
| Worktree AUT-14B | `E:\Proyectos\ChessVoice-AUT14B` (`1a3d5aa`) | VERIFICADO (intacto) |
| **Worktree AUT-14C** | **`E:\Proyectos\ChessVoice-AUT14C`** (`release/reyes-del-ajedrez-1.3-dino-niveles`) | **VERIFICADO (activo)** |
| Aplicación / `applicationId` | **Reyes del Ajedrez** (`com.chessvoice.app`) | VERIFICADO |
| Versión / `versionCode` | `1.2` / `versionCode = 3` (`minSdk = 26`, `targetSdk = 37`) | VERIFICADO |
| Certificado oficial | `CN=Chess Voice, OU=Android, O=Chess Voice, L=Local, C=ES` (`4d0de234d4422ed2f869bf362d8fab77a2edc708b10f811a02ffca4afbc222f1`) | VERIFICADO |
| Motor ASR offline | **Vosk Small ES 0.42** único (`6,432 B / 2 ms` partida · `184 B / 1 ms` calibración) | VERIFICADO |
| Earcons `SoundPool` | `voice_repeat_cue.wav` (`180 ms`, `5,804 B`) + `voice_listen_ready_cue.wav` (`120 ms`, `3,884 B`) | VERIFICADO |
| TTS de Reina | `AndroidSystemTtsSynthesizer` (respaldo) + `SherpaOnnxNeuralSynthesizerBackend` (`sherpa-onnx` v1.13.8, `16 KiB` ELF, `es_MX-claude-high` descargable) | VERIFICADO |
| Niveles y avatares | **30 niveles (`Nivel 1 · 100` → `Nivel 30 · 3000`)** + **30 avatares WebP de dinosaurios (`605.1 KiB`, todos mirando a la derecha)** + `repertoires_v1.db` **`rev=2`** | VERIFICADO |

---

## 2. Historial de candidatos recientes en Escritorio

| Candidato | Fase | Tamaño (MiB) | SHA-256 (prefijo) | Notas clave |
|---|---|---:|---|---|
| `ReyesDelAjedrez-1.3-REINA-NEURONAL-ACTIVA-CANDIDATO.apk` | AUT-13B | 139.56 | `8287f74d61a05dd7…` | Backend nativo `sherpa-onnx` v1.13.8 (`6/6` `.so` `arm64-v8a` en `0x4000`) |
| `ReyesDelAjedrez-1.3-NIVELES-REPERTORIOS-CANDIDATO.apk` | AUT-14 | 139.58 | `24c9d6f3bb9f3997…` | Curva de 30 niveles (`400 → 3190 Elo`) + `repertoires_v1.db` `rev=2` (`229` líneas, `16` guías) |
| `ReyesDelAjedrez-1.3-NIVELES-CALIBRADOS-CANDIDATO.apk` | AUT-14B | 139.58 | `75ac5dcdf02a0d5b…` | Etiquetas `100 → 3000`, calibración Bot-vs-Bot (`L08` `100% → 41.7%` vs `1320`), guardia humana `1–12` |
| **`ReyesDelAjedrez-1.3-DINO-NIVELES-CANDIDATO.apk`** | **AUT-14C** | **140.17** | **`7c8a9d60bbcb42d5…`** | **30 avatares reales de dinosaurios WebP (`605.1 KiB`, 5 fondos negros limpiados por flood-fill, 30/30 mirando a la derecha), integrados en `MatchSetupScreen` y `GameScreen`, TXT `(AUT-14C)`** |

---

## 3. Cambios verificados en AUT-14C

1. **Procesamiento de los 30 PNGs (`F:\ChessLegends_QA_2.1.7\_internal\assets\dinosaurs`):** limpieza de fondo negro sólido mediante *flood-fill* con suavizado en las 5 imágenes RGB (`Baryonyx`, `Diplodocus`, `Microraptor`, `Oviraptor`, `Quetzalcoatlus`), recorte limpio, redimensionado `256×256` RGBA, **volteo horizontal de las 30** (verificado visualmente: las 30 miraban a la izquierda) y exportación a `app/src/main/res/drawable-nodpi/dino_*.webp` (`619,598 B` / **`605.1 KiB`**, `20.2 KiB` promedio).
2. **Mapeo exacto 1..30 (`DifficultyCurve30.kt` + `DinosaurAvatar.kt`):** `avatarName` y `avatarResKey` no nulos y únicos para los 30 niveles (sin placeholders). Mostrados a la izquierda de `Nivel X · Y` (mirando hacia la derecha) en `MatchSetupScreen.kt` y en la barra del oponente de `GameScreen.kt`.
3. **Verificación:** **`181` tests JVM** (`0` fallos, `0` errores, `3` omitidos, comprobando que los 30 WebPs reales existen en `drawable-nodpi/`), **`lintRelease`: `0` errores** (`74` avisos; 1 `ModifierParameter` cosmético en `DinosaurAvatar.kt`), **`5/5` tests instrumentados Android 17** (`5.294 s`, **`AUT13B_SHERPA: NATIVE_LOADED=true`**, **`AUT14_REPERTOIRES: GUIDE_COUNT=16`**), **upgrade in-place `14B → 14C` PASS** (`0` crashes), `zipalign -c -P 16 4` `RC=0`, **`6/6` `.so` `arm64-v8a` en `0x4000`**, `0` librerías prohibidas / `.onnx`.

---

## 4. Pendientes explícitos

- **PENDIENTE (prueba física):** instalar encima `ReyesDelAjedrez-1.3-DINO-NIVELES-CANDIDATO.apk` en **Xiaomi M2101K6G** y **Samsung Galaxy A12**; recorrer el slider `Nivel 1 · 100` → `Nivel 30 · 3000` verificando los 30 dinosaurios nítidos mirando a la derecha, su aparición en pantalla de partida, la voz neuronal `es_MX-claude-high` y la cabecera `(AUT-14C)` en reportes `.txt`.
- **No autorizado todavía:** fusión a `main`, publicación en GitHub Releases ni incremento de versión.
