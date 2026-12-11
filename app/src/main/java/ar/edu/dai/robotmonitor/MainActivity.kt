package ar.edu.dai.robotmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ar.edu.dai.robotmonitor.ui.FleetBannerState
import ar.edu.dai.robotmonitor.ui.OperationOutcome
import ar.edu.dai.robotmonitor.ui.RobotItemUi
import ar.edu.dai.robotmonitor.ui.RobotUiState
import ar.edu.dai.robotmonitor.ui.RobotViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: RobotViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF174C72))) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                RobotScreen(
                    state = state,
                    onRefresh = viewModel::actualizarFlota,
                    onSearchChange = viewModel::onSearchChange,
                    onOnlyCriticalChange = viewModel::onOnlyCriticalChange,
                    onRequestOperation = viewModel::solicitarOperacion,
                    onConsultOperator = viewModel::consultarOperador
                )
            }
        }
    }
}

@Composable
fun RobotScreen(
    state: RobotUiState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onOnlyCriticalChange: (Boolean) -> Unit,
    onRequestOperation: (String) -> Unit,
    onConsultOperator: () -> Unit
) {
    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Robot Operations Monitor", style = MaterialTheme.typography.headlineSmall)
                Text("DAI · Supervisión de flota", style = MaterialTheme.typography.labelMedium)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Operador", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(
                            onClick = onConsultOperator,
                            enabled = !state.operatorLoading
                        ) { Text("Consultar operador") }
                        if (state.operatorLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(state.operatorMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    label = { Text("Buscar por nombre o ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Solo condición crítica", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Estado ERROR o batería < 20%",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = state.onlyCritical,
                        onCheckedChange = onOnlyCriticalChange
                    )
                }
            }
            item {
                Button(
                    onClick = onRefresh,
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Actualizar") }
                if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when (state.bannerState) {
                        FleetBannerState.ERROR_NO_DATA,
                        FleetBannerState.ERROR_WITH_DATA -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = "Última solicitud: ${state.lastOperationSummary}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            item {
                Text(
                    text = "Robots mostrados: ${state.visibleRobots.size} (total en flota: ${state.totalCount})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (state.visibleRobots.isEmpty()) {
                item {
                    val emptyText = when (state.bannerState) {
                        FleetBannerState.INITIAL_LOADING -> "Cargando flota..."
                        FleetBannerState.ERROR_NO_DATA -> "No hay datos almacenados. Tocá Actualizar para reintentar."
                        FleetBannerState.EMPTY_CONFIRMED -> "La flota confirmada está vacía."
                        else -> "Ningún robot coincide con el filtro o la búsqueda actual."
                    }
                    Text(emptyText, style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                items(state.visibleRobots, key = { it.robot.id }) { item ->
                    RobotCard(
                        item = item,
                        onOperation = { onRequestOperation(item.robot.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RobotCard(item: RobotItemUi, onOperation: () -> Unit) {
    val robot = item.robot
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${robot.id} · ${robot.name}", style = MaterialTheme.typography.titleMedium)
                if (robot.isCritical) {
                    Text(
                        text = "CRÍTICO",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            Text("Sector: ${robot.sector}")
            Text("Batería: ${robot.battery}% · Estado: ${robot.status}")
            LinearProgressIndicator(
                progress = (robot.battery / 100f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Antigüedad telemetría: ${item.ageSeconds}s",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = onOperation,
                enabled = item.canRequest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (item.isPending) "Solicitud en curso..." else "Solicitar operación")
            }
            item.blockReason?.let { reason ->
                Text(
                    text = "No disponible: $reason",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            item.operationFeedback?.let { feedback ->
                val color = when (feedback.outcome) {
                    OperationOutcome.REJECTED, OperationOutcome.UNKNOWN -> MaterialTheme.colorScheme.error
                    OperationOutcome.ACCEPTED -> Color(0xFF1B5E20)
                    OperationOutcome.PENDING -> MaterialTheme.colorScheme.primary
                }
                Text(
                    text = feedback.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = color
                )
            }
        }
    }
}