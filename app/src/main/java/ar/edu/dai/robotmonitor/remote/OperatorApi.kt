package ar.edu.dai.robotmonitor.remote

import retrofit2.http.GET

// Directorio ficticio de referencia. No autentica ni autoriza operaciones.
data class OperatorDto(val id: Int, val name: String, val username: String)

interface OperatorApi {
    @GET("users/1")
    suspend fun consultarOperador(): OperatorDto
}
