package com.chessvoice.core.data

enum class MusicPlaybackOrder(val displayName: String) {
    PLAYLIST_LOOP("En orden"),
    SHUFFLE("Aleatorio"),
    SINGLE_LOOP("Bucle pista");

    companion object {
        fun fromKey(key: String?): MusicPlaybackOrder =
            entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: PLAYLIST_LOOP
    }
}

enum class MusicSourceMode(val displayNameEs: String) {
    APP_CATALOG("Música de la app"),
    CUSTOM_FOLDER("Carpeta propia");

    companion object {
        fun fromKey(key: String?): MusicSourceMode =
            entries.firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) } ?: APP_CATALOG

        /**
         * Fallback seguro a `APP_CATALOG` si la carpeta elegida fue borrada, revocada o quedó vacía.
         */
        fun resolveEffective(
            requested: MusicSourceMode,
            folderUri: String?,
            discoveredTrackCount: Int
        ): MusicSourceMode =
            if (requested == CUSTOM_FOLDER && !folderUri.isNullOrBlank() && discoveredTrackCount > 0) {
                CUSTOM_FOLDER
            } else {
                APP_CATALOG
            }
    }
}

data class ClassicalTrack(
    val id: String,
    val composer: String,
    val title: String,
    val subtitle: String,
    val rawName: String,
    val licenseTag: String
)

/**
 * Playlist moderna y enérgica (`AUT-90`): 10 grabaciones reales verificadas bajo **CC0 1.0 Universal**
 * (OpenGameArt, `.ogg` mono 22.05 kHz, Vorbis ~48 kbps, 64–72 s, `loudnorm`, fade-in 1.0 s / fade-out 2.2 s).
 * Aptas para distribución comercial en Google Play Store (cero cláusulas `NC`/`SA`/`BY`).
 *
 * Se conserva el nombre `ClassicalMusicCatalog` para mantener compatibilidad con los llamadores existentes.
 */
object ClassicalMusicCatalog {
    const val DEFAULT_TRACK_ID = "v90_01_rock_champion"

    val all: List<ClassicalTrack> = listOf(
        ClassicalTrack("v90_01_rock_champion", "Rock & Energía", "Riff de Campeón", "Rock instrumental · 132 BPM", "bg_v90_01_rock_champion", "CC0"),
        ClassicalTrack("v90_02_steel_tower", "Rock & Energía", "Torre de Acero", "Hard Rock / Power Chords · 140 BPM", "bg_v90_02_steel_tower", "CC0"),
        ClassicalTrack("v90_03_golden_pulse", "Electrónica & Synth", "Pulso Dorado", "Electrónica / EDM · 128 BPM", "bg_v90_03_golden_pulse", "CC0"),
        ClassicalTrack("v90_04_neon_64", "Electrónica & Synth", "Neón 64", "Synthwave Retro · 124 BPM", "bg_v90_04_neon_64", "CC0"),
        ClassicalTrack("v90_05_lightning_dnb", "Ritmo & Groove", "Ataque Relámpago", "Drum & Bass / Breakbeat · 160 BPM", "bg_v90_05_lightning_dnb", "CC0"),
        ClassicalTrack("v90_06_gambit_funk", "Ritmo & Groove", "Gambito Funk", "Electro-Funk · 118 BPM", "bg_v90_06_gambit_funk", "CC0"),
        ClassicalTrack("v90_07_urban_check", "Urbano & Arcade", "Jaque Urbano", "Trap / Hip-Hop motivacional · 135 BPM", "bg_v90_07_urban_check", "CC0"),
        ClassicalTrack("v90_08_turbo_knight", "Urbano & Arcade", "Caballo Turbo", "Arcade Rock / Chiptune · 144 BPM", "bg_v90_08_turbo_knight", "CC0"),
        ClassicalTrack("v90_09_flow_house", "Flujo & Épico", "Mente en Flujo", "House progresivo · 126 BPM", "bg_v90_09_flow_house", "CC0"),
        ClassicalTrack("v90_10_legend_finale", "Flujo & Épico", "Final de Leyenda", "Épico híbrido / Tráiler · 130 BPM", "bg_v90_10_legend_finale", "CC0")
    )

    private val byId: Map<String, ClassicalTrack> = all.associateBy { it.id }

    fun resolve(id: String?): ClassicalTrack =
        id?.trim()?.lowercase()?.let { byId[it] } ?: byId.getValue(DEFAULT_TRACK_ID)

    fun nextTrack(
        currentId: String,
        order: MusicPlaybackOrder,
        randomSelector: (Int) -> Int = { 0 }
    ): ClassicalTrack {
        val currentIdx = all.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } ?: 0
        return when (order) {
            MusicPlaybackOrder.SINGLE_LOOP -> all[currentIdx]
            MusicPlaybackOrder.PLAYLIST_LOOP -> all[(currentIdx + 1) % all.size]
            MusicPlaybackOrder.SHUFFLE -> {
                if (all.size <= 1) return all[0]
                val candidate = randomSelector(all.size).coerceIn(0, all.lastIndex)
                if (candidate == currentIdx) all[(currentIdx + 1) % all.size] else all[candidate]
            }
        }
    }
}
