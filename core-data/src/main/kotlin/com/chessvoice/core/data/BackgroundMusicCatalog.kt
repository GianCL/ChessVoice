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
 * Playlist motivadora (`AUT-74`): 10 pistas instrumentales alegres y ligeras (`.ogg` mono 22.05 kHz
 * 48 kbps), 100 % originales de Reyes del Ajedrez bajo **CC0 1.0 Universal** (aptas para uso comercial
 * en Google Play, cero cláusulas `NC`/`SA`, con fade-in/fade-out limpio para bucle).
 *
 * Se conserva el nombre `ClassicalMusicCatalog` para mantener compatibilidad con los llamadores existentes.
 */
object ClassicalMusicCatalog {
    const val DEFAULT_TRACK_ID = "mot_01_amanecer"

    val all: List<ClassicalTrack> = listOf(
        ClassicalTrack(
            id = "mot_01_amanecer",
            composer = "Alegres",
            title = "Amanecer en e4",
            subtitle = "Marimba luminosa · 108 BPM",
            rawName = "bg_mot_01_amanecer",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_02_valle_verde",
            composer = "Alegres",
            title = "Valle Verde",
            subtitle = "Optimista y serena · 102 BPM",
            rawName = "bg_mot_02_valle_verde",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_03_torre_dorada",
            composer = "Alegres",
            title = "Torre Dorada",
            subtitle = "Energía positiva · 116 BPM",
            rawName = "bg_mot_03_torre_dorada",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_04_brisa_real",
            composer = "Enfoque",
            title = "Brisa Real",
            subtitle = "Calma y concentración · 96 BPM",
            rawName = "bg_mot_04_brisa_real",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_05_caballo_agil",
            composer = "Energía",
            title = "Caballo Ágil",
            subtitle = "Ritmo ágil · 122 BPM",
            rawName = "bg_mot_05_caballo_agil",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_06_camino_maestro",
            composer = "Enfoque",
            title = "Camino al Maestro",
            subtitle = "Progresión motivadora · 112 BPM",
            rawName = "bg_mot_06_camino_maestro",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_07_chispas_tacticas",
            composer = "Energía",
            title = "Chispas Tácticas",
            subtitle = "Pulso de victoria · 126 BPM",
            rawName = "bg_mot_07_chispas_tacticas",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_08_horarios_de_sol",
            composer = "Enfoque",
            title = "Horizonte de Sol",
            subtitle = "Ambiente feliz · 100 BPM",
            rawName = "bg_mot_08_horarios_de_sol",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_09_dino_aventura",
            composer = "Alegres",
            title = "Dino Aventura",
            subtitle = "Melodía juguetona · 118 BPM",
            rawName = "bg_mot_09_dino_aventura",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "mot_10_marcha_final",
            composer = "Energía",
            title = "Marcha de Campeones",
            subtitle = "Cierre triunfal · 120 BPM",
            rawName = "bg_mot_10_marcha_final",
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
