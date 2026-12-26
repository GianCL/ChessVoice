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
 * Playlist electrónica (`AUT-75`): 5 pistas instrumentales electrónicas ligeras (`.ogg` mono 22.05 kHz
 * 48–64 kbps), 100 % originales de Reyes del Ajedrez bajo **CC0 1.0 Universal** (aptas para uso comercial
 * en Google Play, cero cláusulas `NC`/`SA`, con fade-in/fade-out limpio para bucle).
 *
 * Se conserva el nombre `ClassicalMusicCatalog` para mantener compatibilidad con los llamadores existentes.
 */
object ClassicalMusicCatalog {
    const val DEFAULT_TRACK_ID = "elec_01_synth_pulse"

    val all: List<ClassicalTrack> = listOf(
        ClassicalTrack(
            id = "elec_01_synth_pulse",
            composer = "Synth & Pop",
            title = "Pulso Synthwave",
            subtitle = "Synthwave ligero · 116 BPM",
            rawName = "bg_elec_01_synth_pulse",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "elec_02_neon_pop",
            composer = "Synth & Pop",
            title = "Neón Electropop",
            subtitle = "Electropop suave · 122 BPM",
            rawName = "bg_elec_02_neon_pop",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "elec_03_arcade_quest",
            composer = "Arcade",
            title = "Arcade Quest",
            subtitle = "Chiptune / Arcade · 128 BPM",
            rawName = "bg_elec_03_arcade_quest",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "elec_04_lofi_circuit",
            composer = "Chill & Enfoque",
            title = "Circuito Lo-Fi",
            subtitle = "Lo-fi electrónico · 94 BPM",
            rawName = "bg_elec_04_lofi_circuit",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "elec_05_focus_beat",
            composer = "Chill & Enfoque",
            title = "Beat de Enfoque",
            subtitle = "Electrónica minimal · 112 BPM",
            rawName = "bg_elec_05_focus_beat",
            licenseTag = "CC0"
        )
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
