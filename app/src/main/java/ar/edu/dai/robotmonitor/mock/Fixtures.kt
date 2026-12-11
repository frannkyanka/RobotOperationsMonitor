package ar.edu.dai.robotmonitor.mock

import ar.edu.dai.robotmonitor.remote.RobotDto

enum class FetchMode(val label: String) {
    NORMAL("Flota inicial"),
    LOW_BATTERY("R01 baja al 10%"),
    RECOVERED("R03 vuelve a IDLE"),
    THRESHOLD("R02 al 20%"),
    WORKING("R01 trabajando"),
    EMPTY("Lista vacía (200)"),
    HTTP_ERROR("Error HTTP 503"),
    TIMEOUT("Timeout de consulta"),
    STALE("Telemetría de 60 s"),
    CUSTOM("Flota definida en JSON")
}

enum class OperationMode(val label: String) {
    ACCEPTED("Aceptación"), REJECTED("Rechazo explícito"), TIMEOUT("Sin respuesta")
}

/** Datos deterministas del laboratorio. No representa un robot real. */
object Fixtures {
    fun robots(mode: FetchMode, now: Long): List<RobotDto> {
        if (mode == FetchMode.EMPTY) return emptyList()
        require(mode != FetchMode.HTTP_ERROR && mode != FetchMode.TIMEOUT && mode != FetchMode.CUSTOM)
        val timestamp = now - if (mode == FetchMode.STALE) 60_000L else 2_000L
        val low = mode == FetchMode.LOW_BATTERY || mode == FetchMode.RECOVERED
        return listOf(
            RobotDto("R01", "Atlas", "Recepción", if (low) 10 else 65,
                if (mode == FetchMode.WORKING) "WORKING" else "IDLE", timestamp),
            RobotDto("R02", "Nexo", "Pasillo", if (mode == FetchMode.THRESHOLD) 20 else 15, "IDLE", timestamp),
            RobotDto("R03", "Orion", "Depósito", 80,
                if (mode == FetchMode.RECOVERED) "IDLE" else "ERROR", timestamp)
        )
    }
}
