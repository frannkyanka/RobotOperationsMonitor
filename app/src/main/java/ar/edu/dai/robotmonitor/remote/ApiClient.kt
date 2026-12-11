package ar.edu.dai.robotmonitor.remote

import ar.edu.dai.robotmonitor.mock.MockHttpInterceptor
import ar.edu.dai.robotmonitor.mock.MockSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class ApiClient(private val settings: MockSettings) {
    val mock = MockHttpInterceptor(settings::read)

    suspend fun operatorSource() = withContext(Dispatchers.IO) { settings.read().operatorSource }

    // Cliente de laboratorio: no hay comunicación con un servidor real.
    private val mockRetrofit = Retrofit.Builder()
        .baseUrl("https://robot-exam.invalid/")
        .client(OkHttpClient.Builder()
            .addInterceptor(mock)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val api: RobotApi = mockRetrofit.create(RobotApi::class.java)
    val mockOperator: OperatorApi = mockRetrofit.create(OperatorApi::class.java)

    // Cliente público separado: GET real por HTTPS (443), sin interceptor de mock.
    // No se envían datos de la flota, credenciales ni solicitudes operativas.
    val publicOperator: OperatorApi = Retrofit.Builder()
        .baseUrl("https://jsonplaceholder.typicode.com/")
        .client(OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .build())
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(OperatorApi::class.java)
}
