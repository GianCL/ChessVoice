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
 * Playlist moderna (`AUT-82`): 10 pistas instrumentales alegres y modernas (`.ogg` mono 22.05 kHz
 * 48 kbps), 100 % originales de Reyes del Ajedrez bajo **CC0 1.0 Universal** (aptas para uso comercial
 * en Google Play, cero cláusulas `NC`/`SA`, con fade-in/fade-out limpio para bucle).
 *
 * Se conserva el nombre `ClassicalMusicCatalog` para mantener compatibilidad con los llamadores existentes.
 */
object ClassicalMusicCatalog {
    const val DEFAULT_TRACK_ID = "v82_01_starlight_synth"

    val all: List<ClassicalTrack> = listOf(
        ClassicalTrack("v82_01_starlight_synth", "Synth & Pop", "Pulso Estelar", "Synthwave · 118 BPM", "bg_v82_01_starlight_synth", "CC0"),
        ClassicalTrack("v82_02_solar_pop", "Synth & Pop", "Brillo Solar", "Electropop · 122 BPM", "bg_v82_02_solar_pop", "CC0"),
        ClassicalTrack("v82_03_pixel_knight", "Arcade", "Caballo Pixel", "Arcade / Chiptune · 130 BPM", "bg_v82_03_pixel_knight", "CC0"),
        ClassicalTrack("v82_04_turbo_bishop", "Arcade", "Alfil Turbo", "Chiptune melódico · 126 BPM", "bg_v82_04_turbo_bishop", "CC0"),
        ClassicalTrack("v82_05_velvet_lofi", "Enfoque", "Lo-Fi de Estudio", "Lo-fi enfoque · 92 BPM", "bg_v82_05_velvet_lofi", "CC0"),
        ClassicalTrack("v82_06_modern_piano", "Enfoque", "Piano Moderno", "Piano contemporáneo · 104 BPM", "bg_v82_06_modern_piano", "CC0"),
        ClassicalTrack("v82_07_glass_strings", "Épico & Cuerdas", "Cuerdas de Cristal", "Cuerdas modernas · 108 BPM", "bg_v82_07_glass_strings", "CC0"),
        ClassicalTrack("v82_08_royal_horizon", "Épico & Cuerdas", "Horizonte Real", "Ambient épico suave · 98 BPM", "bg_v82_08_royal_horizon", "CC0"),
        ClassicalTrack("v82_09_island_breeze", "Ritmo", "Brisa Tropical", "Tropical ligero · 114 BPM", "bg_v82_09_island_breeze", "CC0"),
        ClassicalTrack("v82_10_digital_groove", "Ritmo", "Groove Digital", "Funk electrónico · 116 BPM", "bg_v82_10_digital_groove", "CC0")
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
