package ar.edu.dai.robotmonitor.mock

import ar.edu.dai.robotmonitor.remote.RobotDto

enum class OperatorSource { PUBLIC, MOCK }

data class MockRobot(
    val id: String, val name: String, val sector: String,
    val battery: Int, val status: String, val ageSeconds: Long
) {
    init {
        require(id.isNotBlank()) { "ID vacío" }
        require(battery in 0..100) { "Batería fuera de rango: $id" }
        require(status in setOf("IDLE", "WORKING", "ERROR")) { "Estado inválido: $id" }
        require(ageSeconds in 0..31_536_000L) { "Antigüedad inválida: $id" }
    }
    fun toDto(now: Long) = RobotDto(id, name, sector, battery, status, now - ageSeconds * 1000L)
}

data class MockConfig(
    val fetchMode: FetchMode,
    val operationMode: OperationMode,
    val operatorSource: OperatorSource,
    val robots: List<MockRobot> = emptyList()
) {
    init { require(robots.map { it.id }.distinct().size == robots.size) { "IDs duplicados" } }
    fun telemetry(now: Long): List<RobotDto> = if (fetchMode == FetchMode.CUSTOM) {
        robots.map { it.toDto(now) }
    } else Fixtures.robots(fetchMode, now)
}
