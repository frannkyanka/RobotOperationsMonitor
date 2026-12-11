package ar.edu.dai.robotmonitor.mock

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Configuración de laboratorio; se lee en cada petición, fuera del hilo de UI. */
class MockSettings(context: Context) {
    private val app = context.applicationContext
    private val overrideFile = File(app.filesDir, "mock_config.json")

    fun read(): MockConfig = try {
        val text = if (overrideFile.exists()) overrideFile.readText(Charsets.UTF_8)
        else app.assets.open("mock_config.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val json = JSONObject(text.trimStart('\uFEFF'))
        val fetch = FetchMode.valueOf(json.getString("fetchMode"))
        val operation = OperationMode.valueOf(json.getString("operationMode"))
        val operator = OperatorSource.valueOf(json.getString("operatorSource"))
        val robots = if (fetch == FetchMode.CUSTOM) {
            val array = json.getJSONArray("robots")
            List(array.length()) { i ->
                val row = array.getJSONObject(i)
                MockRobot(
                    row.getString("id"), row.getString("name"), row.getString("sector"),
                    row.getInt("battery"), row.getString("status"), row.getLong("ageSeconds")
                )
            }
        } else emptyList()
        MockConfig(fetch, operation, operator, robots)
    } catch (e: Exception) {
        // Una configuración inválida no debe confundirse con una flota vacía.
        throw IOException("mock_config.json inválido: ${e.message}", e)
    }
}
