package ar.edu.dai.robotmonitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.Robot
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.local.RobotDatabase
import ar.edu.dai.robotmonitor.mock.MockSettings
import ar.edu.dai.robotmonitor.remote.ApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FleetBannerState {
    INITIAL_LOADING,
    READY,
    EMPTY_CONFIRMED,
    ERROR_NO_DATA,
    ERROR_WITH_DATA
}

enum class OperationOutcome {
    PENDING,
    ACCEPTED,
    REJECTED,
    UNKNOWN
}

data class RobotOperationFeedback(
    val outcome: OperationOutcome,
    val message: String
)

data class RobotItemUi(
    val robot: Robot,
    val ageSeconds: Long,
    val canRequest: Boolean,
    val blockReason: String?,
    val isPending: Boolean,
    val operationFeedback: RobotOperationFeedback?
)

data class RobotUiState(
    val bannerState: FleetBannerState = FleetBannerState.INITIAL_LOADING,
    val statusMessage: String = "Cargando flota inicial...",
    val isLoading: Boolean = false,
    val searchQuery: String = "",
    val onlyCritical: Boolean = false,
    val totalCount: Int = 0,
    val visibleRobots: List<RobotItemUi> = emptyList(),
    val lastOperationSummary: String = "Sin solicitudes",
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
)

private data class ControlState(
    val isLoading: Boolean = false,
    val hasSynced: Boolean = false,
    val fetchError: String? = null,
    val pendingRobotIds: Set<String> = emptySet(),
    val operationByRobot: Map<String, RobotOperationFeedback> = emptyMap(),
    val lastOperationSummary: String = "Sin solicitudes",
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
)

class RobotViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val repository = RobotRepository(
        context = application,
        dao = RobotDatabase.get(application).robotDao(),
        client = ApiClient(MockSettings(application))
    )

    private val searchQuery = savedStateHandle.getStateFlow(KEY_SEARCH, "")
    private val onlyCritical = savedStateHandle.getStateFlow(KEY_ONLY_CRITICAL, false)
    private val controls = MutableStateFlow(
        ControlState(hasSynced = repository.tieneFlotaConfirmada())
    )

    private val latestRobots = repository.observarFlota()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Reloj en memoria para mantener actualizada la antigüedad y la regla de <= 30s sin llamadas de red.
    private val tickerMs = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }

    val uiState: StateFlow<RobotUiState> = combine(
        latestRobots,
        searchQuery,
        onlyCritical,
        controls,
        tickerMs
    ) { robots, query, criticalOnly, ctrl, nowMs ->
        val filtered = robots
            .filter { !criticalOnly || it.isCritical }
            .filter {
                query.isBlank() ||
                        it.name.contains(query, ignoreCase = true) ||
                        it.id.contains(query, ignoreCase = true)
            }
            .map { robot ->
                val isPending = robot.id in ctrl.pendingRobotIds
                val ageSeconds = ((nowMs - robot.updatedAt) / 1_000L).coerceAtLeast(0L)
                val reason = validarSolicitud(robot, isPending, nowMs)
                RobotItemUi(
                    robot = robot,
                    ageSeconds = ageSeconds,
                    canRequest = reason == null,
                    blockReason = reason,
                    isPending = isPending,
                    operationFeedback = ctrl.operationByRobot[robot.id]
                )
            }

        val hasLocalData = robots.isNotEmpty() || ctrl.hasSynced
        val (bannerState, statusMessage) = when {
            ctrl.isLoading && !hasLocalData ->
                FleetBannerState.INITIAL_LOADING to "Cargando flota inicial..."
            ctrl.fetchError != null && !hasLocalData ->
                FleetBannerState.ERROR_NO_DATA to
                        "Error de comunicación sin datos almacenados: ${ctrl.fetchError}"
            ctrl.fetchError != null && hasLocalData -> {
                val detalleCopia = if (robots.isEmpty()) "flota vacía confirmada" else "${robots.size} robots almacenados"
                FleetBannerState.ERROR_WITH_DATA to
                        "Error al actualizar (${ctrl.fetchError}). Conservando última copia válida ($detalleCopia)."
            }
            robots.isEmpty() && ctrl.hasSynced ->
                FleetBannerState.EMPTY_CONFIRMED to "Flota vacía confirmada (0 robots registrados)."
            ctrl.isLoading ->
                FleetBannerState.READY to "Actualizando flota..."
            else ->
                FleetBannerState.READY to "Flota sincronizada (${robots.size} robots)."
        }

        RobotUiState(
            bannerState = bannerState,
            statusMessage = statusMessage,
            isLoading = ctrl.isLoading,
            searchQuery = query,
            onlyCritical = criticalOnly,
            totalCount = robots.size,
            visibleRobots = filtered,
            lastOperationSummary = ctrl.lastOperationSummary,
            operatorLoading = ctrl.operatorLoading,
            operatorMessage = ctrl.operatorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RobotUiState()
    )

    init {
        actualizarFlota()
    }

    fun onSearchChange(value: String) {
        savedStateHandle[KEY_SEARCH] = value
    }

    fun onOnlyCriticalChange(enabled: Boolean) {
        savedStateHandle[KEY_ONLY_CRITICAL] = enabled
    }

    fun actualizarFlota() {
        if (controls.value.isLoading) return
        controls.update { it.copy(isLoading = true, fetchError = null) }
        viewModelScope.launch {
            try {
                repository.actualizarFlota()
                controls.update { it.copy(hasSynced = true, fetchError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val motivo = e.message?.takeIf { it.isNotBlank() } ?: "fallo de comunicación"
                controls.update { it.copy(fetchError = motivo) }
            } finally {
                controls.update { it.copy(isLoading = false) }
            }
        }
    }

    fun solicitarOperacion(robotId: String) {
        val robot = latestRobots.value.find { it.id == robotId }
        val isPending = robotId in controls.value.pendingRobotIds
        val nowMs = System.currentTimeMillis()

        // Validación obligatoria también fuera del botón al procesar la acción.
        val blockReason = if (robot == null) {
            "Robot $robotId no disponible en la flota actual."
        } else {
            validarSolicitud(robot, isPending, nowMs)
        }

        if (blockReason != null) {
            if (!isPending) {
                controls.update {
                    it.copy(
                        lastOperationSummary = "$robotId · Bloqueada: $blockReason"
                    )
                }
            }
            return
        }

        val pendingFeedback = RobotOperationFeedback(
            outcome = OperationOutcome.PENDING,
            message = "En curso: enviando solicitud..."
        )
        controls.update {
            it.copy(
                pendingRobotIds = it.pendingRobotIds + robotId,
                operationByRobot = it.operationByRobot + (robotId to pendingFeedback),
                lastOperationSummary = "$robotId · Solicitud en curso..."
            )
        }

        viewModelScope.launch {
            try {
                val reply = repository.solicitarOperacion(robotId)
                val feedback = if (reply.accepted) {
                    RobotOperationFeedback(
                        outcome = OperationOutcome.ACCEPTED,
                        message = "Aceptada: ${reply.detail}. La aceptación no demuestra ejecución física."
                    )
                } else {
                    RobotOperationFeedback(
                        outcome = OperationOutcome.REJECTED,
                        message = "Rechazada explícitamente: ${reply.detail}"
                    )
                }
                controls.update {
                    it.copy(
                        pendingRobotIds = it.pendingRobotIds - robotId,
                        operationByRobot = it.operationByRobot + (robotId to feedback),
                        lastOperationSummary = "$robotId · ${feedback.message}"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detalle = e.message?.takeIf { it.isNotBlank() } ?: "sin respuesta"
                val feedback = RobotOperationFeedback(
                    outcome = OperationOutcome.UNKNOWN,
                    message = "Resultado desconocido por falla de comunicación ($detalle). No se reenvía automáticamente."
                )
                controls.update {
                    it.copy(
                        pendingRobotIds = it.pendingRobotIds - robotId,
                        operationByRobot = it.operationByRobot + (robotId to feedback),
                        lastOperationSummary = "$robotId · ${feedback.message}"
                    )
                }
            }
        }
    }

    fun consultarOperador() {
        if (controls.value.operatorLoading) return
        controls.update {
            it.copy(operatorLoading = true, operatorMessage = "Consultando operador...")
        }
        viewModelScope.launch {
            try {
                val info = repository.consultarOperador()
                controls.update {
                    it.copy(
                        operatorMessage = "${info.origin}: ${info.dto.name} (${info.dto.username})"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                controls.update {
                    it.copy(operatorMessage = "No se pudo consultar el operador.")
                }
            } finally {
                controls.update { it.copy(operatorLoading = false) }
            }
        }
    }

    companion object {
        private const val KEY_SEARCH = "search_query"
        private const val KEY_ONLY_CRITICAL = "only_critical"
        private const val MAX_TELEMETRY_AGE_MS = 30_000L

        fun validarSolicitud(robot: Robot, isPending: Boolean, nowMs: Long): String? {
            if (isPending) return "Ya hay una solicitud en curso para este robot."
            if (robot.status != "IDLE") {
                return "Estado ${robot.status}: solo se permite operar en IDLE."
            }
            if (robot.battery < 20) {
                return "Batería insuficiente (${robot.battery}%, mínimo 20%)."
            }
            val ageMs = nowMs - robot.updatedAt
            if (ageMs > MAX_TELEMETRY_AGE_MS) {
                val seconds = (ageMs / 1_000L).coerceAtLeast(0L)
                return "Telemetría desactualizada (${seconds}s, máximo 30s)."
            }
            return null
        }
    }
}