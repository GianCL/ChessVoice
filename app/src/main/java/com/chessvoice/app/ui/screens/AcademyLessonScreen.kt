package com.chessvoice.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.ui.AcademyUiState
import com.chessvoice.app.ui.components.ChessBoardView
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.app.ui.theme.toBoardPalette
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.AppPreferences

/**
 * Vista interactiva de lección y evaluación corta de la **Academia de ajedrez** (AUT-CHESSVOICE-19).
 */
@Composable
fun AcademyLessonScreen(
    state: AcademyUiState,
    preferences: AppPreferences,
    onBack: () -> Unit,
    onSquareClick: (Square) -> Unit,
    onMoveDrag: (Square, Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onHintClick: () -> Unit,
    onResetClick: () -> Unit,
    onSpeakLesson: () -> Unit,
    onNextLesson: () -> Unit,
    onQuizPassed: () -> Unit,
    onOpenRelatedOpening: (String) -> Unit
) {
    val boardPalette = remember(preferences.selectedBoardThemeId, preferences.boardTheme) { preferences.toBoardPalette() }
    val module = state.module
    val lesson = state.lesson
    var selectedQuizIdx by remember(module.id, state.showQuiz) { mutableIntStateOf(-1) }
    var quizFeedback by remember(module.id, state.showQuiz) { mutableStateOf<Pair<Boolean, String>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Transparent)
    ) {
        // Barra superior
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ChessVoiceColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = module.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = ChessVoiceColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (state.showQuiz) {
                        "Evaluación final del módulo"
                    } else {
                        "Lección ${lesson.orderIndex} de ${module.lessons.size} · ${lesson.title}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ChessVoiceColors.AccentGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!state.showQuiz) {
                IconButton(onClick = onSpeakLesson, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Escuchar con Reina",
                        tint = ChessVoiceColors.AccentEmerald
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.showQuiz) {
                // Evaluación breve al cerrar el módulo
                val quiz = module.quiz
                Card(
                    colors = CardDefaults.cardColors(containerColor = ChessVoiceColors.Surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ChessVoiceColors.AccentBlue.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.School, contentDescription = null, tint = ChessVoiceColors.AccentGold)
                            Text(
                                text = "Evaluación · ${module.badgeTitle}",
                                style = MaterialTheme.typography.titleMedium,
                                color = ChessVoiceColors.TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = quiz.question,
                            style = MaterialTheme.typography.bodyLarge,
                            color = ChessVoiceColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        quiz.options.forEachIndexed { idx, opt ->
                            val isSelected = selectedQuizIdx == idx
                            Surface(
                                color = if (isSelected) ChessVoiceColors.AccentBlueSoft else ChessVoiceColors.SurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        if (isSelected) ChessVoiceColors.AccentBlue else ChessVoiceColors.Divider,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        selectedQuizIdx = idx
                                        val ok = idx == quiz.correctOptionIndex
                                        quizFeedback = ok to if (ok) {
                                            "¡Correcto! ${quiz.explanationEs}"
                                        } else {
                                            "Inténtalo de nuevo. Piensa en el objetivo principal del módulo."
                                        }
                                        if (ok) onQuizPassed()
                                    }
                            ) {
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ChessVoiceColors.TextPrimary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        quizFeedback?.let { (ok, msg) ->
                            Surface(
                                color = if (ok) ChessVoiceColors.AccentEmerald.copy(alpha = 0.16f) else ChessVoiceColors.ErrorCoral.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ChessVoiceColors.TextPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Button(
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                        ) {
                            Text("Volver a la Academia", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                // Objetivo en español
                Surface(
                    color = ChessVoiceColors.Surface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = lesson.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ChessVoiceColors.TextPrimary
                        )
                        Text(
                            text = lesson.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextSecondary
                        )
                    }
                }

                // Tablero real interactivo
                ChessBoardView(
                    board = state.board,
                    palette = boardPalette,
                    pieceSet = preferences.pieceSet,
                    flipped = state.flipped,
                    selectedSquare = state.selectedSquare,
                    legalTargets = state.legalTargets,
                    lastMove = state.lastMove,
                    hintFromSquare = state.hintFromSquare,
                    hintToSquare = state.hintToSquare,
                    showCoordinates = preferences.showCoordinates,
                    showLegalHints = preferences.showLegalMoveHints,
                    enabled = !state.solved,
                    pendingPromotionMoves = state.pendingPromotionMoves,
                    onPromotionSelected = onPromotionSelected,
                    onDismissPromotion = onDismissPromotion,
                    onMoveDrag = onMoveDrag,
                    onSquareClick = onSquareClick
                )

                // Feedback inmediato + explicación al resolver
                val fbBg = when {
                    state.solved -> ChessVoiceColors.AccentEmerald.copy(alpha = 0.16f)
                    state.isError -> ChessVoiceColors.ErrorCoral.copy(alpha = 0.16f)
                    else -> ChessVoiceColors.SurfaceElevated
                }
                Surface(
                    color = fbBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            when {
                                state.solved -> ChessVoiceColors.AccentEmerald
                                state.isError -> ChessVoiceColors.ErrorCoral
                                else -> ChessVoiceColors.Divider
                            },
                            RoundedCornerShape(10.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.solved) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ChessVoiceColors.AccentEmerald)
                        }
                        Text(
                            text = state.feedbackMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = ChessVoiceColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Controles de lección
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onHintClick,
                        modifier = Modifier.weight(0.85f).height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Lightbulb, contentDescription = null, tint = ChessVoiceColors.AccentGold, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Pista", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSpeakLesson,
                        modifier = Modifier.weight(0.95f).height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = ChessVoiceColors.AccentEmerald, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Escuchar", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onResetClick,
                        modifier = Modifier.weight(1.3f).height(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Volver a empezar", modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Volver a empezar", fontSize = 10.sp, maxLines = 1)
                    }
                }

                val openingKw = lesson.openingKeyword
                if (!openingKw.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onOpenRelatedOpening(openingKw) },
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Ver repertorio «$openingKw» en Aprender", fontSize = 12.sp)
                    }
                }

                if (state.solved) {
                    val isLastInModule = lesson.orderIndex >= module.lessons.size
                    Button(
                        onClick = onNextLesson,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ChessVoiceColors.AccentEmerald)
                    ) {
                        Text(
                            text = if (isLastInModule) "Ir a evaluación del módulo" else "Siguiente lección",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
