package com.chessvoice.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessvoice.app.R
import com.chessvoice.app.ui.theme.BoardPalette
import com.chessvoice.app.ui.theme.ChessVoiceColors
import com.chessvoice.core.chess.ChessBoard
import com.chessvoice.core.chess.Color as ChessColor
import com.chessvoice.core.chess.Move
import com.chessvoice.core.chess.Piece
import com.chessvoice.core.chess.PieceType
import com.chessvoice.core.chess.Square
import com.chessvoice.core.data.PieceSetId

fun Piece.toDrawableRes(pieceSet: PieceSetId = PieceSetId.CBURNETT): Int = when (pieceSet) {
    PieceSetId.CBURNETT -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_wb
        Piece.WHITE_ROOK -> R.drawable.piece_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_wq
        Piece.WHITE_KING -> R.drawable.piece_wk
        Piece.BLACK_PAWN -> R.drawable.piece_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_bb
        Piece.BLACK_ROOK -> R.drawable.piece_br
        Piece.BLACK_QUEEN -> R.drawable.piece_bq
        Piece.BLACK_KING -> R.drawable.piece_bk
    }
    PieceSetId.MERIDA -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_merida_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_merida_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_merida_wb
        Piece.WHITE_ROOK -> R.drawable.piece_merida_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_merida_wq
        Piece.WHITE_KING -> R.drawable.piece_merida_wk
        Piece.BLACK_PAWN -> R.drawable.piece_merida_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_merida_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_merida_bb
        Piece.BLACK_ROOK -> R.drawable.piece_merida_br
        Piece.BLACK_QUEEN -> R.drawable.piece_merida_bq
        Piece.BLACK_KING -> R.drawable.piece_merida_bk
    }
    PieceSetId.KOSAL -> when (this) {
        Piece.WHITE_PAWN -> R.drawable.piece_kosal_wp
        Piece.WHITE_KNIGHT -> R.drawable.piece_kosal_wn
        Piece.WHITE_BISHOP -> R.drawable.piece_kosal_wb
        Piece.WHITE_ROOK -> R.drawable.piece_kosal_wr
        Piece.WHITE_QUEEN -> R.drawable.piece_kosal_wq
        Piece.WHITE_KING -> R.drawable.piece_kosal_wk
        Piece.BLACK_PAWN -> R.drawable.piece_kosal_bp
        Piece.BLACK_KNIGHT -> R.drawable.piece_kosal_bn
        Piece.BLACK_BISHOP -> R.drawable.piece_kosal_bb
        Piece.BLACK_ROOK -> R.drawable.piece_kosal_br
        Piece.BLACK_QUEEN -> R.drawable.piece_kosal_bq
        Piece.BLACK_KING -> R.drawable.piece_kosal_bk
    }
}

@Composable
fun ChessBoardView(
    board: ChessBoard,
    palette: BoardPalette,
    pieceSet: PieceSetId = PieceSetId.CBURNETT,
    flipped: Boolean,
    selectedSquare: Square?,
    legalTargets: Set<Square>,
    lastMove: Move?,
    hintFromSquare: Square? = null,
    hintToSquare: Square? = null,
    showCoordinates: Boolean = true,
    showLegalHints: Boolean = true,
    enabled: Boolean = true,
    onSquareClick: (Square) -> Unit,
    modifier: Modifier = Modifier
) {
    val checkedKingSquare = if (board.inCheck(board.sideToMove)) {
        (0..63).firstOrNull { idx ->
            val p = board.pieceAt(idx)
            p != null && p.color == board.sideToMove && p.type == PieceType.KING
        }?.let { Square(it) }
    } else {
        null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .border(1.5.dp, ChessVoiceColors.Divider, RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            for (row in 0..7) {
                val rank = if (flipped) row else 7 - row
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    for (col in 0..7) {
                        val file = if (flipped) 7 - col else col
                        val sq = Square.of(file, rank)
                        val isLight = sq.isLightSquare
                        val isLastMove = lastMove != null && (sq == lastMove.from || sq == lastMove.to)
                        val isSelected = selectedSquare == sq
                        val isLegalTarget = showLegalHints && sq in legalTargets
                        val isHint = sq == hintFromSquare || sq == hintToSquare
                        val isCheckedKing = sq == checkedKingSquare
                        val piece = board.pieceAt(sq)

                        val baseColor = when {
                            isLastMove -> if (isLight) palette.lastMoveLight else palette.lastMoveDark
                            else -> if (isLight) palette.lightSquare else palette.darkSquare
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(baseColor)
                                .then(
                                    if (isSelected) Modifier.background(palette.selectedSquare) else Modifier
                                )
                                .then(
                                    if (isCheckedKing) Modifier.background(palette.checkHighlight.copy(alpha = 0.55f)) else Modifier
                                )
                                .then(
                                    if (isHint) Modifier.border(3.dp, palette.hintHighlight) else Modifier
                                )
                                .clickable(enabled = enabled) { onSquareClick(sq) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (piece != null) {
                                Image(
                                    painter = painterResource(id = piece.toDrawableRes(pieceSet)),
                                    contentDescription = "${piece.type.name} ${sq.algebraic}",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(2.dp)
                                )
                            }

                            if (isLegalTarget) {
                                if (piece != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(3.dp)
                                            .border(3.dp, Color(0x9910202E), CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x7010202E))
                                    )
                                }
                            }

                            if (showCoordinates) {
                                val coordColor = if (isLight) palette.coordOnLight else palette.coordOnDark
                                if (col == 0) {
                                    Text(
                                        text = sq.rankChar.toString(),
                                        color = coordColor,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(start = 2.dp, top = 1.dp)
                                    )
                                }
                                if (row == 7) {
                                    Text(
                                        text = sq.fileChar.toString(),
                                        color = coordColor,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PromotionPickerDialog(
    color: ChessColor,
    pieceSet: PieceSetId = PieceSetId.CBURNETT,
    onSelect: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        PieceType.QUEEN to "Dama",
        PieceType.ROOK to "Torre",
        PieceType.BISHOP to "Alfil",
        PieceType.KNIGHT to "Caballo"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Elegir coronación") },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for ((type, label) in options) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ChessVoiceColors.SurfaceElevated,
                        modifier = Modifier
                            .clickable { onSelect(type) }
                            .padding(2.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = Piece.of(color, type).toDrawableRes(pieceSet)),
                                contentDescription = label,
                                modifier = Modifier.size(46.dp)
                            )
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
