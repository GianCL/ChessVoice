package com.chessvoice.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.Normalizer
import java.util.UUID

@Serializable
enum class RatingSource(val labelEs: String) {
    CLASSIC("FIDE Clásico"),
    RAPID("FIDE Rápidas"),
    BLITZ("FIDE Blitz"),
    NONE("Sin Elo")
}

@Serializable
data class ResolvedRating(
    val value: Int,
    val source: RatingSource,
    val month: String = ""
)

/**
 * Perfil completo del jugador (AUT-CHESSVOICE-23).
 * - `email` y `fullName` se guardan **privados** (nunca se devuelven en rankings públicos).
 * - En el ranking público se muestra únicamente `displayName` (**Primer nombre + inicial del primer apellido**).
 */
@Serializable
data class PlayerProfileState(
    val schemaVersion: Int = 1,
    val playerId: String = "",
    val onboardingCompleted: Boolean = false,
    val offlineOnly: Boolean = false,
    val email: String = "",
    val fullName: String = "",
    /**
     * AUT-50: nombres y apellidos separados (retrocompatibles) + ID/título FIDE opcionales.
     */
    val givenNames: String = "",
    val paternalSurname: String = "",
    val maternalSurname: String = "",
    val fideId: String = "",
    val fideTitle: String = "",
    val fideRating: Int = 0,
    val fideRapidRating: Int = 0,
    val fideBlitzRating: Int = 0,
    val ratingMonth: String = "",
    val lichessUsername: String = "",
    val chessComUsername: String = "",
    val birthYear: Int = 0,
    val age: Int = 0,
    val academy: String = DEFAULT_ACADEMY,
    val countryCode: String = "PE",
    val city: String = "Lima",
    val localAvatarPath: String = "",
    val updatedAtEpochMs: Long = 0L
) {
    val displayName: String
        get() = formatPublicDisplayName(fullName)

    /**
     * AUT-50: etiqueta pública del ranking basada en apellidos (fallback seguro a `displayName`).
     */
    val rankingDisplayName: String
        get() = formatSurnamesDisplay(
            paternalSurname = paternalSurname,
            maternalSurname = maternalSurname,
            fallbackDisplayName = displayName
        )

    /**
     * AUT-50-FULL-IDENTITY: identidad completa para el ranking público (nombres + paterno + materno),
     * con fallback seguro a registros heredados.
     */
    val fullIdentityDisplayName: String
        get() = formatFullIdentityDisplay(
            givenNames = givenNames,
            paternalSurname = paternalSurname,
            maternalSurname = maternalSurname,
            fallbackDisplayName = displayName
        )

    val validFideTitle: String
        get() = sanitizeFideTitle(fideTitle, fideId)

    /**
     * AUT-52: Elo único resuelto por cascada FIDE Clásicas → Rápidas → Blitz.
     */
    val resolvedRating: ResolvedRating
        get() = resolveUnifiedRating(
            classic = fideRating,
            rapid = fideRapidRating,
            blitz = fideBlitzRating,
            ratingMonth = ratingMonth
        )

    fun needsMonthlyRatingRefresh(nowMonth: String = currentRatingMonth()): Boolean =
        fideId.isNotBlank() && needsMonthlyRefresh(ratingMonth, nowMonth)

    val hasCompleteSurnames: Boolean
        get() = hasValidBothSurnames(paternalSurname, maternalSurname)

    val hasCompleteFullIdentity: Boolean
        get() = hasValidFullIdentity(givenNames, paternalSurname, maternalSurname)

    /**
     * AUT-CHESSVOICE-29: iniciales compactas para el avatar circular en Inicio.
     */
    val avatarInitials: String
        get() = initialsForName(displayName.ifBlank { fullName })

    val category: String
        get() = categoryForAge(effectiveAge())

    fun effectiveAge(referenceYear: Int = currentYear()): Int =
        effectiveAgeFor(birthYear = birthYear, legacyAge = age, referenceYear = referenceYear)

    fun migrateLegacyAgeToBirthYear(referenceYear: Int = currentYear()): PlayerProfileState =
        if (birthYear == 0 && age in MIN_AGE..MAX_AGE) {
            copy(birthYear = referenceYear - age)
        } else {
            this
        }

    val academyNorm: String
        get() = normalizeAcademy(academy)

    val isReadyForOnlineRanking: Boolean
        get() = !offlineOnly &&
            fullName.trim().length >= 2 &&
            effectiveAge() in MIN_AGE..MAX_AGE &&
            DinoRankingComparator.cleanCityDisplay(city).length >= 2

    /**
     * AUT-CHESSVOICE-28: determina si el usuario tiene una sesión de Google activa
     * (por correo vinculado o token cifrado disponible) y no está en modo invitado.
     */
    fun isGoogleSessionActive(hasStoredToken: Boolean): Boolean =
        !offlineOnly && (email.isNotBlank() || hasStoredToken)

    /**
     * AUT-CHESSVOICE-28 (estándar Chess.com / Lichess):
     * - Quien ya inició sesión con Google entra directo al menú principal.
     * - Quien está como invitado ve la pantalla amable al iniciar en frío.
     */
    fun shouldShowWelcomePromptOnLaunch(hasStoredToken: Boolean): Boolean =
        !isGoogleSessionActive(hasStoredToken)

    /**
     * AUT-CHESSVOICE-28: el botón «Cerrar sesión» solo aparece con sesión Google activa.
     */
    fun shouldShowSignOutButton(hasStoredToken: Boolean): Boolean =
        isGoogleSessionActive(hasStoredToken)

    fun hasReadableAvatar(isGoogleSignedIn: Boolean, fileExists: (String) -> Boolean): Boolean =
        isGoogleSignedIn && localAvatarPath.isNotBlank() && fileExists(localAvatarPath)

    /**
     * Cierra la sesión local de Google volviendo a estado invitado sin borrar progreso local
     * ni el respaldo en Cloudflare D1.
     */
    fun signOutToGuest(nowMs: Long = System.currentTimeMillis()): PlayerProfileState = copy(
        onboardingCompleted = true,
        offlineOnly = true,
        email = "",
        fullName = "",
        localAvatarPath = "",
        updatedAtEpochMs = nowMs
    )

    fun ensurePlayerId(fallback: String = ""): PlayerProfileState = when {
        playerId.length >= 8 -> this
        fallback.length >= 8 -> copy(playerId = fallback)
        else -> copy(playerId = UUID.randomUUID().toString())
    }

    companion object {
        const val DEFAULT_ACADEMY = "Independiente"
        const val MIN_AGE = 4
        const val MAX_AGE = 99

        fun currentYear(): Int = java.time.Year.now().value

        fun currentRatingMonth(
            year: Int = currentYear(),
            month: Int = java.time.LocalDate.now().monthValue
        ): String = "%04d-%02d".format(year, month.coerceIn(1, 12))

        fun needsMonthlyRefresh(storedMonth: String?, nowMonth: String = currentRatingMonth()): Boolean =
            storedMonth?.trim().orEmpty() != nowMonth.trim()

        fun resolveUnifiedRating(
            classic: Int,
            rapid: Int,
            blitz: Int,
            ratingMonth: String = ""
        ): ResolvedRating {
            val cleanMonth = ratingMonth.trim()
            return when {
                classic > 0 -> ResolvedRating(classic, RatingSource.CLASSIC, cleanMonth)
                rapid > 0 -> ResolvedRating(rapid, RatingSource.RAPID, cleanMonth)
                blitz > 0 -> ResolvedRating(blitz, RatingSource.BLITZ, cleanMonth)
                else -> ResolvedRating(0, RatingSource.NONE, cleanMonth)
            }
        }

        fun isValidBirthYear(year: Int, referenceYear: Int = currentYear()): Boolean =
            year in (referenceYear - MAX_AGE)..(referenceYear - MIN_AGE)

        fun effectiveAgeFor(birthYear: Int, legacyAge: Int, referenceYear: Int = currentYear()): Int = when {
            isValidBirthYear(birthYear, referenceYear) -> (referenceYear - birthYear).coerceIn(MIN_AGE, MAX_AGE)
            legacyAge in MIN_AGE..MAX_AGE -> legacyAge
            else -> 0
        }

        fun formatAcademyInputInitial(rawAcademy: String): String {
            val clean = rawAcademy.trim()
            return if (clean.isEmpty() || clean.equals(DEFAULT_ACADEMY, ignoreCase = true)) "" else clean
        }

        /**
         * Regla oficial de nombre público (sin alias separado):
         * - `"Mateo García"` → `"Mateo G."`
         * - `"Ana Sofía López Ruiz"` → `"Ana L."` (primer nombre + inicial del primer apellido)
         * - `"Carlos"` → `"Carlos"`
         * - vacío → `"Jugador"`
         */
        fun formatPublicDisplayName(rawFullName: String): String {
            val cleaned = rawFullName.trim().replace(Regex("""\s+"""), " ")
            if (cleaned.isEmpty()) return "Jugador"
            val parts = cleaned.split(" ").filter { it.isNotBlank() }
            if (parts.isEmpty()) return "Jugador"
            val firstName = parts[0].replaceFirstChar { it.uppercaseChar() }
            if (parts.size == 1) return firstName
            val lastNameIdx = if (parts.size >= 4) 2 else 1
            val lastInitial = parts[lastNameIdx].firstOrNull { it.isLetter() }?.uppercaseChar()
                ?: return firstName
            return "$firstName $lastInitial."
        }

        val ALLOWED_FIDE_TITLES: Set<String> = setOf(
            "GM", "IM", "FM", "CM", "WGM", "WIM", "WFM", "WCM"
        )

        fun sanitizeFideTitle(rawTitle: String?, fideId: String?): String {
            if (fideId.isNullOrBlank() || fideId.filter(Char::isDigit).length < 5) return ""
            val clean = rawTitle?.trim()?.uppercase().orEmpty()
            return if (clean in ALLOWED_FIDE_TITLES) clean else ""
        }

        fun formatFullIdentityDisplay(
            givenNames: String,
            paternalSurname: String,
            maternalSurname: String,
            fallbackDisplayName: String = ""
        ): String {
            val given = cleanNameToken(givenNames)
            val pat = cleanNameToken(paternalSurname)
            val mat = cleanNameToken(maternalSurname)
            val parts = listOf(given, pat, mat).filter { it.isNotEmpty() }
            return if (parts.isNotEmpty()) parts.joinToString(" ") else fallbackDisplayName.trim()
        }

        fun hasValidFullIdentity(
            givenNames: String,
            paternalSurname: String,
            maternalSurname: String
        ): Boolean = DinoLeaderboardGuards.isValidRankedName(givenNames) &&
            hasValidBothSurnames(paternalSurname, maternalSurname)

        /**
         * AUT-50: formatea el nombre público del ranking mostrando **solo apellidos**.
         * Si un registro antiguo solo tiene `displayName`, realiza fallback seguro.
         */
        fun formatSurnamesDisplay(
            paternalSurname: String,
            maternalSurname: String,
            fallbackDisplayName: String = ""
        ): String {
            val pat = cleanNameToken(paternalSurname)
            val mat = cleanNameToken(maternalSurname)
            return when {
                pat.isNotEmpty() && mat.isNotEmpty() -> "$pat $mat"
                pat.isNotEmpty() -> pat
                mat.isNotEmpty() -> mat
                else -> fallbackDisplayName.trim()
            }
        }

        private fun cleanNameToken(raw: String): String =
            raw.trim()
                .replace(Regex("""\s+"""), " ")
                .split(" ")
                .filter { it.isNotBlank() }
                .joinToString(" ") { token ->
                    token.lowercase().replaceFirstChar { it.uppercaseChar() }
                }

        fun hasValidBothSurnames(paternalSurname: String, maternalSurname: String): Boolean =
            DinoLeaderboardGuards.isValidRankedName(paternalSurname) &&
                DinoLeaderboardGuards.isValidRankedName(maternalSurname)

        /**
         * Divide un nombre completo heredado o proveniente de Google en `(nombres, paterno, materno)`.
         */
        fun splitFullName(rawFullName: String): Triple<String, String, String> {
            val parts = rawFullName.trim().replace(Regex("""\s+"""), " ").split(" ").filter { it.isNotBlank() }
            return when {
                parts.isEmpty() -> Triple("", "", "")
                parts.size == 1 -> Triple(parts[0], "", "")
                parts.size == 2 -> Triple(parts[0], parts[1], "")
                parts.size == 3 -> Triple(parts[0], parts[1], parts[2])
                else -> Triple(parts.dropLast(2).joinToString(" "), parts[parts.size - 2], parts.last())
            }
        }

        fun initialsForName(rawName: String): String {
            val parts = rawName.trim()
                .replace(".", "")
                .split(Regex("""\s+"""))
                .filter { it.isNotBlank() }
            if (parts.isEmpty()) return "J"
            val first = parts[0].firstOrNull { it.isLetter() }?.uppercaseChar() ?: 'J'
            if (parts.size == 1) return first.toString()
            val second = parts[1].firstOrNull { it.isLetter() }?.uppercaseChar()
            return if (second != null) "$first$second" else first.toString()
        }

        /**
         * Calcula automáticamente la categoría por edad (`Sub-8` .. `Open`).
         */
        fun categoryForAge(age: Int): String = when {
            age in 1..8 -> "Sub-8"
            age in 9..10 -> "Sub-10"
            age in 11..12 -> "Sub-12"
            age in 13..14 -> "Sub-14"
            age in 15..16 -> "Sub-16"
            age in 17..18 -> "Sub-18"
            else -> "Open"
        }

        /**
         * Normaliza etiquetas de categoría heredadas (`"Libre"` / vacío → `"Open"`).
         */
        fun normalizeCategoryLabel(raw: String?): String {
            val clean = raw?.trim().orEmpty()
            return if (clean.isEmpty() || clean.equals("Libre", ignoreCase = true)) "Open" else clean
        }

        fun cleanAcademy(raw: String): String {
            val cleaned = raw.trim().replace(Regex("""\s+"""), " ").take(60)
            return if (cleaned.length >= 2) cleaned else DEFAULT_ACADEMY
        }

        fun normalizeAcademy(raw: String): String {
            val nfd = Normalizer.normalize(cleanAcademy(raw), Normalizer.Form.NFD)
            return nfd.replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
                .lowercase()
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        fun isValidEmail(raw: String): Boolean {
            val t = raw.trim()
            return t.isEmpty() || Regex("""^[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}$""").matches(t)
        }
    }
}

/**
 * Almacén local atómico (`player_profile_v1.json`), retrocompatible con `ignoreUnknownKeys = true`.
 */
class FilePlayerProfileStore(
    private val file: File
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(): PlayerProfileState {
        if (!file.exists() || !file.isFile) return PlayerProfileState().ensurePlayerId()
        return runCatching {
            json.decodeFromString<PlayerProfileState>(file.readText(Charsets.UTF_8))
                .ensurePlayerId()
                .migrateLegacyAgeToBirthYear()
        }.getOrElse { PlayerProfileState().ensurePlayerId() }
    }

    @Synchronized
    fun save(state: PlayerProfileState) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(state.ensurePlayerId()), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }
}
