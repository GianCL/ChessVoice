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
 * Playlist moderna y enérgica (`AUT-93`): 10 grabaciones instrumentales verificadas de **Nihonichi Free BGM**
 * (`https://nihonichi-bgm.com/en/commercial-music-license/` — uso comercial permitido, integración en
 * juegos/apps permitida, atribución opcional no obligatoria, `.ogg` mono 22.05 kHz, Vorbis ~48 kbps,
 * 70 s, `loudnorm`, fade-in 1.0 s / fade-out 2.2 s).
 *
 * Nota de transparencia: pistas generadas con Suno AI bajo plan de pago del operador; prohibida la
 * redistribución/venta de los archivos de audio por separado fuera de la app. Ver `LICENSES/LICENSES.md` §6.
 *
 * Se conserva el nombre `ClassicalMusicCatalog` para mantener compatibilidad con los llamadores existentes.
 */
object ClassicalMusicCatalog {
    const val DEFAULT_TRACK_ID = "v93_01_battle_chess"

    val all: List<ClassicalTrack> = listOf(
        ClassicalTrack("v93_01_battle_chess", "Batalla & Épico", "Pacto Carmesí", "Battle BGM · 142 BPM", "bg_v93_01_battle_chess", "Nihonichi Free BGM"),
        ClassicalTrack("v93_02_power_rock", "Rock & Energía", "Bis de Rock", "Hard Rock · 146 BPM", "bg_v93_02_power_rock", "Nihonichi Free BGM"),
        ClassicalTrack("v93_03_neon_synth", "Electrónica & Synth", "Señal Neón", "Synthwave · 130 BPM", "bg_v93_03_neon_synth", "Nihonichi Free BGM"),
        ClassicalTrack("v93_04_edm_rush", "Electrónica & Synth", "Onda de Pulso", "EDM / Dance · 129 BPM", "bg_v93_04_edm_rush", "Nihonichi Free BGM"),
        ClassicalTrack("v93_05_turbo_dnb", "Ritmo & Velocidad", "Carril Turbo", "Drum & Bass · 174 BPM", "bg_v93_05_turbo_dnb", "Nihonichi Free BGM"),
        ClassicalTrack("v93_06_electro_funk", "Groove & Urbano", "Soda en Azotea", "City Pop / Funk · 112 BPM", "bg_v93_06_electro_funk", "Nihonichi Free BGM"),
        ClassicalTrack("v93_07_urban_trap", "Groove & Urbano", "Fiebre del Oro", "Trap / Hip-Hop · 140 BPM", "bg_v93_07_urban_trap", "Nihonichi Free BGM"),
        ClassicalTrack("v93_08_arcade_game", "Arcade & Final", "Aventura 8-Bit", "Chiptune / Arcade · 140 BPM", "bg_v93_08_arcade_game", "Nihonichi Free BGM"),
        ClassicalTrack("v93_09_hero_cinema", "Batalla & Épico", "Juramento Celestial", "Épico híbrido · 135 BPM", "bg_v93_09_hero_cinema", "Nihonichi Free BGM"),
        ClassicalTrack("v93_10_house_focus", "Arcade & Final", "Euforia de Festival", "House progresivo · 126 BPM", "bg_v93_10_house_focus", "Nihonichi Free BGM")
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
