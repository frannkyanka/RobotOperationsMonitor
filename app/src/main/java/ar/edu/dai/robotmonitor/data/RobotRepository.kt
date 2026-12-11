package ar.edu.dai.robotmonitor.data

import android.content.Context
import ar.edu.dai.robotmonitor.local.RobotDao
import ar.edu.dai.robotmonitor.local.RobotEntity
import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.OperationReply
import ar.edu.dai.robotmonitor.remote.OperatorDto
import ar.edu.dai.robotmonitor.remote.RobotDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class Robot(
    val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long
) {
    val isCritical: Boolean
        get() = status == "ERROR" || battery < 20
}

data class OperatorInfo(
    val origin: String,
    val dto: OperatorDto
)

class RobotRepository(
    context: Context,
    private val dao: RobotDao,
    private val client: ApiClient
) {
    private val prefs = context.applicationContext
        .getSharedPreferences("robot_monitor_prefs", Context.MODE_PRIVATE)

    fun observarFlota(): Flow<List<Robot>> = dao.observarTodos().map { entities ->
        entities.map { it.toDomain() }
    }

    fun tieneFlotaConfirmada(): Boolean = prefs.getBoolean(KEY_HAS_SYNCED, false)

    suspend fun actualizarFlota() = withContext(Dispatchers.IO) {
        val remotos = client.api.obtenerRobots()
        dao.reemplazarTodos(remotos.map { it.toEntity() })
        prefs.edit().putBoolean(KEY_HAS_SYNCED, true).apply()
    }

    suspend fun solicitarOperacion(robotId: String): OperationReply = withContext(Dispatchers.IO) {
        client.api.solicitarOperacion(robotId)
    }

    suspend fun consultarOperador(): OperatorInfo = withContext(Dispatchers.IO) {
        val publico = client.operatorSource() == OperatorSource.PUBLIC
        val origen = if (publico) "HTTPS público" else "Mock local"
        val api = if (publico) client.publicOperator else client.mockOperator
        OperatorInfo(origen, api.consultarOperador())
    }

    private fun RobotEntity.toDomain() = Robot(
        id = id,
        name = name,
        sector = sector,
        battery = battery,
        status = status,
        updatedAt = updatedAt
    )

    private fun RobotDto.toEntity() = RobotEntity(
        id = id,
        name = name,
        sector = sector,
        battery = battery,
        status = status,
        updatedAt = updatedAt
    )

    companion object {
        private const val KEY_HAS_SYNCED = "has_synced_fleet"
    }
}