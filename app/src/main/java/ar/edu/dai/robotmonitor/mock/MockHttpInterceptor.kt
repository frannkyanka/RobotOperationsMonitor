package ar.edu.dai.robotmonitor.mock

import android.util.Log
import ar.edu.dai.robotmonitor.remote.OperationReply
import ar.edu.dai.robotmonitor.remote.OperatorDto
import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

/** Mock HTTP en proceso: no llama a chain.proceed(), no abre sockets, no usa DNS. */
class MockHttpInterceptor(
    private val config: () -> MockConfig,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val fetchDelayMs: Long = 600,
    private val operationDelayMs: Long = 1800
) : Interceptor {
    private val gson = Gson()
    val getCount = AtomicInteger(0)
    val postCount = AtomicInteger(0)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url().encodedPath()
        fun json(code: Int, message: String, payload: Any): Response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(message)
            .header("Content-Type", "application/json; charset=utf-8")
            .body(ResponseBody.create(MediaType.parse("application/json; charset=utf-8"), gson.toJson(payload)))
            .build()

        // Retrofit suspend despacha la llamada HTTP mediante OkHttp; esta demora es del mock.
        // La lógica de laboratorio no valida reglas de operación: es tarea del estudiante.
        if (request.method() == "GET" && path == "/robots") {
            val count = getCount.incrementAndGet()
            val settings = config()
            val mode = settings.fetchMode
            Log.i("RobotMock", "GET /robots #$count mode=$mode")
            val sampleTime = now()
            waitMock(fetchDelayMs, chain)
            return when (mode) {
                FetchMode.HTTP_ERROR -> json(503, "Service Unavailable", mapOf("error" to "Servicio no disponible"))
                FetchMode.TIMEOUT -> throw SocketTimeoutException("Timeout simulado de consulta")
                else -> json(200, "OK", settings.telemetry(sampleTime))
            }
        }
        if (request.method() == "POST" && Regex("^/robots/[^/]+/operations$").matches(path)) {
            val count = postCount.incrementAndGet()
            val mode = config().operationMode
            Log.i("RobotMock", "POST $path #$count mode=$mode")
            waitMock(operationDelayMs, chain)
            return when (mode) {
                OperationMode.ACCEPTED -> json(200, "OK", OperationReply(true, "Solicitud aceptada por el gateway"))
                OperationMode.REJECTED -> json(200, "OK", OperationReply(false, "Solicitud rechazada por el gateway"))
                OperationMode.TIMEOUT -> throw SocketTimeoutException("Respuesta de operación no recibida")
            }
        }
        // Alternativa local al GET público, con el mismo contrato JSON.
        // No se contabiliza como consulta de flota ni altera sus escenarios.
        if (request.method() == "GET" && path == "/users/1") {
            waitMock(300, chain)
            return json(200, "OK", OperatorDto(1, "Operador de laboratorio", "demo"))
        }
        return json(404, "Not Found", mapOf("error" to "Ruta inexistente"))
    }

    private fun waitMock(ms: Long, chain: Interceptor.Chain) {
        var remaining = ms
        while (remaining > 0) {
            if (chain.call().isCanceled()) throw IOException("Llamada cancelada")
            val slice = minOf(remaining, 50L)
            try { Thread.sleep(slice) } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Mock interrumpido", e)
            }
            remaining -= slice
        }
        if (chain.call().isCanceled()) throw IOException("Llamada cancelada")
    }
}
