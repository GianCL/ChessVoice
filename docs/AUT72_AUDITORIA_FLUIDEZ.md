# AUT-72 — Auditoría de fluidez y optimizaciones (gama baja 720p / 3 GB RAM)

Fecha: `2026-12-25` · Worktree: `E:\Proyectos\ChessVoice-AUT27` · Rama: `feat/aut12j-screen-scanner` · Base: `ae1296c` (APK #92, `versionCode=59`) → **APK #93 (`versionCode=60`)**.

---

## 1. Hallazgos reales encontrados (antes vs. después)

| # | Área | Hallazgo | Clasificación | Antes | Después |
|---|---|---|---|---|---|
| 1 | **Regreso de Dino Tácticas (lista 167 temas)** | `DinoTaskBrowserView` componía las **167** tarjetas `DinoPremiumTaskCard` de golpe dentro de `Column + verticalScroll` y perdía el filtro y scroll al volver | `VERIFICADO` | Re-creación ansiosa de 167 tarjetas + reset de scroll y categoría | **`LazyColumn(state = browserListState)`** con `key = { it.id }` + `contentType = "dino_task"`, y estado `selectedCategory`/`browserListState` elevado a `DinoTacticsScreen` |
| 2 | **Ranking Top 100 (`DinoLeaderboardView`)** | Las hasta **100** filas `DinoLeaderboardRowCard` se montaban ansiosamente dentro de `Column + verticalScroll` | `VERIFICADO` | 100 nodos simultáneos en composición | **`LazyColumn`** con `key` estable (`"${rank}_${playerId}_${nickname}"`) y `contentType = "lb_row"` |
| 3 | **Recomposiciones raíz por voz (`MainActivity.kt`)** | `val bubbleVoiceState by controller.voiceState.collectAsState()` en la raíz de `ChessVoiceTheme` | `VERIFICADO` | Cada parcial de Vosk o cambio de pipeline recomponía toda la app | Eliminado `collectAsState()` de raíz; sincronización imperativa en **`LaunchedEffect`** hacia `menuBubblePlayer.voicePipelineState` (`0` recomposiciones raíz) |
| 4 | **Ticks de reloj vs. tablero (`DinoActiveTaskView`)** | `startDinoTimerLoop()` emite un tick cada `1,000 ms`, recomponiendo `DinoActiveTaskView` mientras `ChessBoard` no sobrescribe `equals()` | `VERIFICADO` | Revisión de parámetros del tablero en cada tick | Extraído **`DinoIsolatedBoardSlot`** sin dependencia a `DinoTacticsSessionState` (solo `hintsAllowed` y `finished`) |
| 5 | **Orden inteligente en Inicio (`MainMenuScreen.kt`)** | `trainingItems = listOf(...)` se recreaba en cada recomposición, invalidando `remember(trainingItems, ...)` | `VERIFICADO` | `SmartUsageOrder.sortByUsage` se ejecutaba en cada recomposición | **`remember(usageCounts, usageLastSeenMs)`** memoriza solo el orden de claves |
| 6 | **I/O en transiciones (`ChessVoiceController.kt`)** | `navigateTo(...)` lanzaba `prefsStore.save(nextPrefs)` inmediatamente en cada toque de navegación | `VERIFICADO` | Escrituras de disco redundantes durante transiciones rápidas | **Debounce de `1,500 ms`** con `prefsSaveJob` en `persistDispatcher` (`Dispatchers.IO.limitedParallelism(1)`), con flush síncrono en `onDestroy` |
| 7 | **Audio / Memoria (`MenuBubbleSoundPlayer.kt` & `BoardMoveAnimations.kt`)** | `SoundPool` (`maxStreams=2`, `3,200 B` WAV), listas de partículas `private val` inmutables, `release()` en `onDispose` y `cancel()` en `exitDinoTaskToList()`/`onDestroy` | `VERIFICADO` | Sin fugas ni lectura de los 167 PGN al volver | Sin cambios necesarios (ya limpio) |

> **Nota de aislamiento:** `TwoPlayerMatchScreen.kt` permaneció intacto (**0 bytes modificados**, `MAX_DEX_REGISTERS_2P <= 244`, siempre `< 256`). Los 167 PGN solo se leen **una vez** en `ensureDinoTasksIndexLoaded()` (`Dispatchers.IO`).

---

## 2. Qué conviene validar en el Samsung A12 (3 GB RAM, 720p)

1. **Volver de un ejercicio a la lista de 167 temas:** comprobar que el regreso es instantáneo, **sin tirón**, manteniendo la **categoría elegida** y la **posición exacta de scroll**.
2. **Scroll rápido en Dino Tácticas y Ranking Top 100:** fluidez sostenida sin saltos ni picos de RAM (`dumpsys meminfo com.chessvoice.app`).
3. **Resolución de Dino Tácticas (Competitivo, cronómetro 60 s):** comprobar avance suave del reloj sin parpadeos en el tablero ni artefactos en capturas (fix `AUT-71`).
4. **Sonido de burbuja (`menu_bubble_tap.wav`):** confirmar que suena limpio al navegar entre Inicio/Ejercicios/Aprender/Jugar/Más, que se apaga si se desactiva el switch en Ajustes, y que **nunca** suena cuando **Vosk** escucha o **Reina** habla.
5. **Logcat:** confirmar `FATAL=0 / VerifyError=0 / ANR=0` y ausencia de tirones de GC tras 2–3 minutos de uso.
