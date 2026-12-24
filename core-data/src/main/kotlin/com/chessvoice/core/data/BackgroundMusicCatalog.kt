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

data class ClassicalTrack(
    val id: String,
    val composer: String,
    val title: String,
    val subtitle: String,
    val rawName: String,
    val licenseTag: String
)

/**
 * Playlist clásica verificada: 5 Mozart + 5 Beethoven (100 % Dominio Público / CC0).
 * Todas las pistas provienen de Wikimedia Commons / Musopen con `AttributionRequired: false`.
 */
object ClassicalMusicCatalog {
    const val DEFAULT_TRACK_ID = "mozart_k545"

    val all: List<ClassicalTrack> = listOf(
        // === MOZART (5) ===
        ClassicalTrack(
            id = "mozart_k545",
            composer = "Mozart",
            title = "Sonata K. 545, I. Allegro",
            subtitle = "Sonata facile",
            rawName = "bg_mozart_k545",
            licenseTag = "Public domain"
        ),
        ClassicalTrack(
            id = "mozart_k525",
            composer = "Mozart",
            title = "Serenata K. 525, I. Allegro",
            subtitle = "Eine kleine Nachtmusik",
            rawName = "bg_mozart_k525",
            licenseTag = "Public domain"
        ),
        ClassicalTrack(
            id = "mozart_k545_andante",
            composer = "Mozart",
            title = "Sonata K. 545, II. Andante",
            subtitle = "Piano clásico sereno",
            rawName = "bg_mozart_k545_andante",
            licenseTag = "Public domain"
        ),
        ClassicalTrack(
            id = "mozart_k331",
            composer = "Mozart",
            title = "Sonata K. 331, III. Alla Turca",
            subtitle = "Marcha Turca",
            rawName = "bg_mozart_k331",
            licenseTag = "Public domain"
        ),
        ClassicalTrack(
            id = "mozart_k511",
            composer = "Mozart",
            title = "Rondó en La menor, K. 511",
            subtitle = "Pieza lírica de piano",
            rawName = "bg_mozart_k511",
            licenseTag = "Public domain"
        ),
        // === BEETHOVEN (5) ===
        ClassicalTrack(
            id = "beethoven_fur_elise",
            composer = "Beethoven",
            title = "Para Elisa (WoO 59)",
            subtitle = "Bagatela en La menor",
            rawName = "bg_beethoven_fur_elise",
            licenseTag = "Public domain"
        ),
        ClassicalTrack(
            id = "beethoven_moonlight",
            composer = "Beethoven",
            title = "Claro de Luna, Op. 27 N.º 2",
            subtitle = "I. Adagio sostenuto",
            rawName = "bg_beethoven_moonlight",
            licenseTag = "Public domain"
        ),
        ClassicalTrack(
            id = "beethoven_pathetique",
            composer = "Beethoven",
            title = "Patética, Op. 13, II. Adagio",
            subtitle = "Adagio cantabile",
            rawName = "bg_beethoven_pathetique",
            licenseTag = "CC0"
        ),
        ClassicalTrack(
            id = "beethoven_minuet",
            composer = "Beethoven",
            title = "Minueto en Sol mayor",
            subtitle = "WoO 10, N.º 2",
            rawName = "bg_beethoven_minuet",
            licenseTag = "Public domain"
        ),
        ClassicalTrack(
            id = "beethoven_ode",
            composer = "Beethoven",
            title = "Oda a la Alegría",
            subtitle = "Sinfonía N.º 9, Op. 125",
            rawName = "bg_beethoven_ode",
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
