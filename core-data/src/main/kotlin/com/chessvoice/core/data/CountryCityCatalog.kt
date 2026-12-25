package com.chessvoice.core.data

/**
 * Catálogo curado de países ISO-2 y ciudades para el filtro de Ciudad del ranking (`AUT-50`).
 * Siempre ofrece la opción `Otra` para permitir texto libre sin bloquear a ningún jugador.
 */
data class CountryOption(
    val code: String,
    val displayName: String,
    val cities: List<String>
)

object CountryCityCatalog {
    const val OTHER_CITY_OPTION = "Otra"

    val countries: List<CountryOption> = listOf(
        CountryOption(
            code = "PE",
            displayName = "Perú",
            cities = listOf(
                "Lima", "Arequipa", "Trujillo", "Cusco", "Chiclayo", "Piura",
                "Iquitos", "Huancayo", "Tacna", "Puno", "Juliaca", "Chimbote",
                "Cajamarca", "Ica", "Ayacucho", "Huánuco", "Pucallpa", "Tarapoto",
                "Tumbes", "Moquegua", "Huaraz", "Callao"
            )
        ),
        CountryOption(
            code = "AR",
            displayName = "Argentina",
            cities = listOf(
                "Buenos Aires", "Córdoba", "Rosario", "Mendoza", "La Plata",
                "Tucumán", "Mar del Plata", "Salta", "Santa Fe", "San Juan", "Neuquén"
            )
        ),
        CountryOption(
            code = "BO",
            displayName = "Bolivia",
            cities = listOf("La Paz", "Santa Cruz", "Cochabamba", "Sucre", "Oruro", "Tarija", "Potosí")
        ),
        CountryOption(
            code = "BR",
            displayName = "Brasil",
            cities = listOf("São Paulo", "Rio de Janeiro", "Brasília", "Salvador", "Belo Horizonte", "Curitiba", "Porto Alegre")
        ),
        CountryOption(
            code = "CL",
            displayName = "Chile",
            cities = listOf("Santiago", "Valparaíso", "Concepción", "La Serena", "Antofagasta", "Temuco", "Viña del Mar")
        ),
        CountryOption(
            code = "CO",
            displayName = "Colombia",
            cities = listOf("Bogotá", "Medellín", "Cali", "Barranquilla", "Cartagena", "Bucaramanga", "Pereira", "Manizales")
        ),
        CountryOption(
            code = "CR",
            displayName = "Costa Rica",
            cities = listOf("San José", "Alajuela", "Cartago", "Heredia", "Liberia")
        ),
        CountryOption(
            code = "CU",
            displayName = "Cuba",
            cities = listOf("La Habana", "Santiago de Cuba", "Camagüey", "Santa Clara", "Holguín")
        ),
        CountryOption(
            code = "DO",
            displayName = "República Dominicana",
            cities = listOf("Santo Domingo", "Santiago", "La Vega", "San Pedro de Macorís", "Punta Cana")
        ),
        CountryOption(
            code = "EC",
            displayName = "Ecuador",
            cities = listOf("Quito", "Guayaquil", "Cuenca", "Ambato", "Manta", "Loja", "Machala")
        ),
        CountryOption(
            code = "ES",
            displayName = "España",
            cities = listOf(
                "Madrid", "Barcelona", "Valencia", "Sevilla", "Zaragoza", "Málaga",
                "Bilbao", "Murcia", "Palma", "Alicante", "Valladolid", "Córdoba",
                "Granada", "Vigo", "Gijón"
            )
        ),
        CountryOption(
            code = "MX",
            displayName = "México",
            cities = listOf(
                "Ciudad de México", "Guadalajara", "Monterrey", "Puebla", "Tijuana",
                "Mérida", "Querétaro", "León", "Cancún", "Toluca", "San Luis Potosí"
            )
        ),
        CountryOption(
            code = "PA",
            displayName = "Panamá",
            cities = listOf("Ciudad de Panamá", "David", "Colón", "Santiago", "Chitré")
        ),
        CountryOption(
            code = "PY",
            displayName = "Paraguay",
            cities = listOf("Asunción", "Ciudad del Este", "Encarnación", "Luque", "San Lorenzo")
        ),
        CountryOption(
            code = "US",
            displayName = "Estados Unidos",
            cities = listOf("Miami", "New York", "Los Angeles", "Houston", "Chicago", "Orlando", "Dallas", "San Diego")
        ),
        CountryOption(
            code = "UY",
            displayName = "Uruguay",
            cities = listOf("Montevideo", "Salto", "Paysandú", "Maldonado", "Punta del Este")
        ),
        CountryOption(
            code = "VE",
            displayName = "Venezuela",
            cities = listOf("Caracas", "Maracaibo", "Valencia", "Barquisimeto", "Maracay", "Mérida")
        )
    )

    private val byCode: Map<String, CountryOption> = countries.associateBy { it.code }

    fun findCountry(countryCode: String?): CountryOption? {
        val cc = countryCode?.trim()?.uppercase().orEmpty()
        return byCode[cc]
    }

    fun citiesOnlyForCountry(countryCode: String?): List<String> =
        findCountry(countryCode)?.cities.orEmpty()

    fun citiesForCountry(countryCode: String?): List<String> =
        citiesOnlyForCountry(countryCode) + OTHER_CITY_OPTION

    fun isCuratedCity(countryCode: String?, city: String?): Boolean {
        val clean = city?.trim().orEmpty()
        if (clean.isEmpty()) return false
        return citiesOnlyForCountry(countryCode).any { it.equals(clean, ignoreCase = true) }
    }

    /**
     * AUT-51: detecta si `city` pertenece explícitamente a la lista curada de otro país
     * (p. ej. `Ciudad de Panamá` mientras el país seleccionado es `PE`) para evitar residuos.
     */
    fun isCityOwnedByAnotherCountry(countryCode: String?, city: String?): Boolean {
        val clean = city?.trim().orEmpty()
        if (clean.isEmpty()) return false
        if (isCuratedCity(countryCode, clean)) return false
        val cc = countryCode?.trim()?.uppercase().orEmpty()
        return countries.any { c ->
            !c.code.equals(cc, ignoreCase = true) &&
                c.cities.any { it.equals(clean, ignoreCase = true) }
        }
    }

    fun resolveCityForCountry(countryCode: String?, currentCity: String?): String {
        val clean = currentCity?.trim().orEmpty()
        if (clean.isEmpty() || isCityOwnedByAnotherCountry(countryCode, clean)) {
            return citiesOnlyForCountry(countryCode).firstOrNull().orEmpty()
        }
        return clean
    }
}
