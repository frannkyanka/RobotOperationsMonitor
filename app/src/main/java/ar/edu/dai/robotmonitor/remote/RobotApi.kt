package ar.edu.dai.robotmonitor.remote

import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface RobotApi {
    @GET("robots")
    suspend fun obtenerRobots(): List<RobotDto>

    @POST("robots/{id}/operations")
    suspend fun solicitarOperacion(@Path("id") id: String): OperationReply
}
