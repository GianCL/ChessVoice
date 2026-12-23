package com.chessvoice.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chessvoice.app.R
import com.chessvoice.core.engine.DifficultyLevels30
import com.chessvoice.core.engine.DifficultyTier30
import com.chessvoice.core.personalities.PersonalityProfile

/**
 * Mapeo exacto 1..30 de avatares reales de dinosaurios (sin placeholders, todos mirando a la derecha).
 */
@DrawableRes
fun dinosaurAvatarDrawableRes(avatarResKey: String): Int = when (avatarResKey) {
    "dino_bebe" -> R.drawable.dino_bebe
    "dino_compsognathus" -> R.drawable.dino_compsognathus
    "dino_microraptor" -> R.drawable.dino_microraptor
    "dino_protoceratops" -> R.drawable.dino_protoceratops
    "dino_oviraptor" -> R.drawable.dino_oviraptor
    "dino_gallimimus" -> R.drawable.dino_gallimimus
    "dino_pachycephalosaurus" -> R.drawable.dino_pachycephalosaurus
    "dino_parasaurolophus" -> R.drawable.dino_parasaurolophus
    "dino_iguanodon" -> R.drawable.dino_iguanodon
    "dino_stegosaurus" -> R.drawable.dino_stegosaurus
    "dino_ankylosaurus" -> R.drawable.dino_ankylosaurus
    "dino_triceratops" -> R.drawable.dino_triceratops
    "dino_diplodocus" -> R.drawable.dino_diplodocus
    "dino_brachiosaurus" -> R.drawable.dino_brachiosaurus
    "dino_plesiosaurus" -> R.drawable.dino_plesiosaurus
    "dino_pteranodon" -> R.drawable.dino_pteranodon
    "dino_dilophosaurus" -> R.drawable.dino_dilophosaurus
    "dino_velociraptor" -> R.drawable.dino_velociraptor
    "dino_deinonychus" -> R.drawable.dino_deinonychus
    "dino_baryonyx" -> R.drawable.dino_baryonyx
    "dino_carnotaurus" -> R.drawable.dino_carnotaurus
    "dino_allosaurus" -> R.drawable.dino_allosaurus
    "dino_carcharodontosaurus" -> R.drawable.dino_carcharodontosaurus
    "dino_giganotosaurus" -> R.drawable.dino_giganotosaurus
    "dino_spinosaurus" -> R.drawable.dino_spinosaurus
    "dino_tyrannosaurus_rex" -> R.drawable.dino_tyrannosaurus_rex
    "dino_mosasaurus" -> R.drawable.dino_mosasaurus
    "dino_quetzalcoatlus" -> R.drawable.dino_quetzalcoatlus
    "dino_indoraptor" -> R.drawable.dino_indoraptor
    "dino_indominus_rex" -> R.drawable.dino_indominus_rex
    else -> R.drawable.dino_bebe
}

fun dinosaurTierForProfile(profile: PersonalityProfile): DifficultyTier30 =
    DifficultyLevels30.closestForElo(profile.targetElo)

@Composable
fun DinosaurAvatar(
    tier: DifficultyTier30,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    Image(
        painter = painterResource(id = dinosaurAvatarDrawableRes(tier.avatarResKey)),
        contentDescription = tier.avatarName,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size)
    )
}
