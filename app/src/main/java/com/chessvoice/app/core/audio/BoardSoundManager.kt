package com.chessvoice.app.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.chessvoice.app.R
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.GameStatus
import com.chessvoice.core.chess.Move
import com.chessvoice.core.data.MatchOutcome
import java.util.EnumMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class BoardSoundEffect(val rawResId: Int, val guardDurationMs: Long, val hapticMs: Long) {
    MOVE(R.raw.sound_move, guardDurationMs = 170L, hapticMs = 14L),
    CAPTURE(R.raw.sound_capture, guardDurationMs = 170L, hapticMs = 24L),
    CHECK(R.raw.sound_check, guardDurationMs = 220L, hapticMs = 34L),
    CASTLE(R.raw.sound_castle, guardDurationMs = 230L, hapticMs = 20L),
    PROMOTE(R.raw.sound_promote, guardDurationMs = 260L, hapticMs = 32L),
    ILLEGAL(R.raw.move_error_sfx, guardDurationMs = 180L, hapticMs = 40L),
    VICTORY(R.raw.sound_victory, guardDurationMs = 280L, hapticMs = 45L),
    DEFEAT(R.raw.sound_defeat, guardDurationMs = 280L, hapticMs = 35L),
    DRAW(R.raw.sound_draw, guardDurationMs = 260L, hapticMs = 28L)
}

/**
 * Gestor ligero y de baja latencia de efectos sonoros del tablero y vibración opcional
 * (AUT-CHESSVOICE-12D Sección 11):
 * - Carga diferida (lazy) fuera del hilo principal: 0 ms de impacto en arranque frío de Inicio.
 * - `SoundPool` con `USAGE_GAME` + `CONTENT_TYPE_SONIFICATION` (máx. 2 canales).
 * - Deduplicación (80 ms) para evitar solapamientos o sonidos fantasma.
 * - Notifica `onEffectPlayed(durationMs)` para coordinar la guardia breve del micrófono sin reiniciar Vosk.
 * - Se invoca EXCLUSIVAMENTE en jugadas realmente aplicadas (nunca al restaurar partidas ni navegar historial).
 */
class BoardSoundManager(
    context: Context,
    private val onEffectPlayed: (guardDurationMs: Long) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val loaderExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "ChessVoice-SoundPool").apply { isDaemon = true }
    }

    @Volatile private var soundPool: SoundPool? = null
    private val soundIds = EnumMap<BoardSoundEffect, Int>(BoardSoundEffect::class.java)
    private val loadedIds = HashSet<Int>()
    private val initRequested = AtomicBoolean(false)
    @Volatile private var released = false

    @Volatile private var soundsEnabled: Boolean = true
    @Volatile private var volume: Float = 0.85f
    @Volatile private var hapticEnabled: Boolean = true
    @Volatile private var lastPlayTimestampMs: Long = 0L
    @Volatile private var lastPlayedEffect: BoardSoundEffect? = null

    fun configure(
        soundsEnabled: Boolean,
        volume: Float,
        hapticEnabled: Boolean
    ) {
        this.soundsEnabled = soundsEnabled
        this.volume = volume.coerceIn(0f, 1f)
        this.hapticEnabled = hapticEnabled
    }

    fun ensurePreloadedAsync() {
        if (released || !soundsEnabled) return
        if (!initRequested.compareAndSet(false, true)) return
        loaderExecutor.execute {
            if (released) return@execute
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(2)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        synchronized(loadedIds) { loadedIds.add(sampleId) }
                    }
                }
                for (effect in BoardSoundEffect.entries) {
                    val id = pool.load(appContext, effect.rawResId, 1)
                    synchronized(soundIds) { soundIds[effect] = id }
                }
                soundPool = pool
            }
        }
    }

    /**
     * Selecciona el efecto sonoro correcto según la jugada aplicada y el estado resultante del tablero.
     */
    fun playForAppliedMove(
        boardBefore: ChessBoard,
        move: Move,
        statusAfter: GameStatus
    ) {
        val effect = selectEffectForMove(boardBefore, move, statusAfter)
        play(effect)
    }

    fun playGameOver(outcome: MatchOutcome) {
        val effect = when (outcome) {
            MatchOutcome.WIN -> BoardSoundEffect.VICTORY
            MatchOutcome.LOSS -> BoardSoundEffect.DEFEAT
            MatchOutcome.DRAW -> BoardSoundEffect.DRAW
        }
        play(effect)
    }

    fun playIllegalMove() {
        play(BoardSoundEffect.ILLEGAL)
    }

    fun play(effect: BoardSoundEffect) {
        if (released) return
        val now = SystemClock.elapsedRealtime()
        if (lastPlayedEffect == effect && (now - lastPlayTimestampMs) < DEDUP_WINDOW_MS) {
            return
        }
        lastPlayedEffect = effect
        lastPlayTimestampMs = now

        if (hapticEnabled) {
            triggerHaptic(effect.hapticMs)
        }
        if (effect == BoardSoundEffect.ILLEGAL) {
            com.chessvoice.app.ui.components.BoardFeedbackBus.emitErrorShake()
        }

        if (!soundsEnabled || volume <= 0.01f) return
        ensurePreloadedAsync()

        val pool = soundPool ?: return
        val sampleId = synchronized(soundIds) { soundIds[effect] } ?: return
        val isLoaded = synchronized(loadedIds) { sampleId in loadedIds }
        if (!isLoaded) return

        val v = volume.coerceIn(0f, 1f)
        onEffectPlayed(effect.guardDurationMs)
        runCatching {
            pool.play(sampleId, v, v, 1, 0, 1.0f)
        }
    }

    fun release() {
        released = true
        runCatching { soundPool?.release() }
        soundPool = null
        synchronized(soundIds) { soundIds.clear() }
        synchronized(loadedIds) { loadedIds.clear() }
        runCatching { loaderExecutor.shutdownNow() }
    }

    private fun triggerHaptic(durationMs: Long) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(durationMs.coerceIn(10L, 60L), VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs.coerceIn(10L, 60L))
            }
        }
    }

    companion object {
        private const val DEDUP_WINDOW_MS = 80L

        fun selectEffectForMove(
            boardBefore: ChessBoard,
            move: Move,
            statusAfter: GameStatus
        ): BoardSoundEffect = when {
            statusAfter is GameStatus.Checkmate -> BoardSoundEffect.CHECK
            statusAfter is GameStatus.Ongoing && statusAfter.inCheck -> BoardSoundEffect.CHECK
            move.promotion != null -> BoardSoundEffect.PROMOTE
            move.isCastleKingSide || move.isCastleQueenSide -> BoardSoundEffect.CASTLE
            boardBefore.pieceAt(move.to) != null || move.isEnPassant -> BoardSoundEffect.CAPTURE
            else -> BoardSoundEffect.MOVE
        }
    }
}
