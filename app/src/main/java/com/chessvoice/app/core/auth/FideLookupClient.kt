package com.chessvoice.app.core.auth

import com.chessvoice.app.core.tactics.DinoLeaderboardClient
import com.chessvoice.core.data.DinoRankingComparator
import com.chessvoice.core.data.PlayerProfileState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Datos básicos devueltos por una consulta asistida de ID FIDE (`AUT-50`).
 */
@Serializable
data class FidePlayerInfo(
    val fideId: String = "",
    val fullName: String = "",
    val firstName: String = "",
    val paternalSurname: String = "",
    val maternalSurname: String = "",
    val countryCode: String = "",
    val title: String = "",
    val rating: Int = 0,
    val rapidRating: Int = 0,
    val blitzRating: Int = 0,
    val ratingMonth: String = ""
)

sealed interface FideLookupResult {
    data class Success(val info: FidePlayerInfo) : FideLookupResult
    data object InvalidId : FideLookupResult
    data object NotFound : FideLookupResult
    data class Unavailable(val reasonEs: String) : FideLookupResult
}

/**
 * Cliente ligero y tolerante a fallos para autocompletado opcional por ID FIDE (`AUT-50`).
 * - Caché en memoria por sesión.
 * - Timeout de 5 s; ante falta de red o respuesta inválida degrada a llenado manual sin bloquear guardado.
 */
object FideLookupClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = LinkedHashMap<String, FidePlayerInfo>()

    fun parseFideId(raw: String?): String? {
        val digits = raw?.filter(Char::isDigit).orEmpty()
        return digits.takeIf { it.length in 5..10 }
    }

    /**
     * Parsea la respuesta JSON del Worker/servicio FIDE (soporta `Surname, Firstname` o campos separados).
     */
    fun parseFideJsonResponse(body: String): FidePlayerInfo? = runCatching {
        val raw = json.decodeFromString<FidePlayerInfo>(body)
        val cleanId = parseFideId(raw.fideId) ?: return null
        val (first, pat, mat) = when {
            raw.paternalSurname.isNotBlank() || raw.maternalSurname.isNotBlank() ->
                Triple(raw.firstName.trim(), raw.paternalSurname.trim(), raw.maternalSurname.trim())
            raw.fullName.contains(",") -> {
                val sides = raw.fullName.split(",", limit = 2)
                val surnames = sides[0].trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                val firsts = sides.getOrElse(1) { "" }.trim()
                Triple(
                    firsts,
                    surnames.firstOrNull().orEmpty(),
                    surnames.drop(1).joinToString(" ")
                )
            }
            raw.fullName.isNotBlank() -> PlayerProfileState.splitFullName(raw.fullName)
            else -> Triple(raw.firstName.trim(), "", "")
        }
        val cc = raw.countryCode.trim().uppercase().let {
            if (it.length == 2 && it.all { c -> c in 'A'..'Z' }) it else ""
        }
        if (first.isBlank() && pat.isBlank() && mat.isBlank()) return null
        FidePlayerInfo(
            fideId = cleanId,
            fullName = raw.fullName.ifBlank { listOf(first, pat, mat).filter { it.isNotBlank() }.joinToString(" ") },
            firstName = first,
            paternalSurname = pat,
            maternalSurname = mat,
            countryCode = cc.ifBlank { DinoRankingComparator.normalizeCountryCode("PE") },
            title = PlayerProfileState.sanitizeFideTitle(raw.title, cleanId),
            rating = raw.rating.coerceIn(0, 3500),
            rapidRating = raw.rapidRating.coerceIn(0, 3500),
            blitzRating = raw.blitzRating.coerceIn(0, 3500),
            ratingMonth = raw.ratingMonth.trim().ifBlank { PlayerProfileState.currentRatingMonth() }
        )
    }.getOrNull()

    suspend fun lookupByFideId(
        rawId: String,
        baseUrl: String = DinoLeaderboardClient.LEADERBOARD_BASE_URL
    ): FideLookupResult {
        val fideId = parseFideId(rawId) ?: return FideLookupResult.InvalidId
        val nowMonth = PlayerProfileState.currentRatingMonth()
        synchronized(cache) {
            cache[fideId]?.takeIf { !PlayerProfileState.needsMonthlyRefresh(it.ratingMonth, nowMonth) }
                ?.let { return FideLookupResult.Success(it) }
        }
        if (baseUrl.isBlank()) {
            return FideLookupResult.Unavailable("Servicio FIDE no disponible offline. Completa tus datos manualmente.")
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val enc = URLEncoder.encode(fideId, "UTF-8")
                val endpoint = "${baseUrl.trimEnd('/')}/api/fide/lookup?id=$enc"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                }
                try {
                    when (conn.responseCode) {
                        in 200..299 -> {
                            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            val info = parseFideJsonResponse(body)
                            if (info != null) {
                                synchronized(cache) { cache[fideId] = info }
                                FideLookupResult.Success(info)
                            } else {
                                FideLookupResult.NotFound
                            }
                        }
                        404 -> FideLookupResult.NotFound
                        else -> FideLookupResult.Unavailable(
                            "Consulta FIDE no disponible por ahora. Puedes guardar tus datos manualmente."
                        )
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrElse {
                FideLookupResult.Unavailable(
                    "Sin conexión para consultar FIDE. Puedes completar y guardar tu perfil manualmente."
                )
            }
        }
    }
}
