package ar.edu.dai.robotmonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import ar.edu.dai.robotmonitor.domain.RobotFilter
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.unit.dp
import ar.edu.dai.robotmonitor.ui.components.RobotCard

@Composable
fun RobotScreen(
    state: RobotUiState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (RobotFilter) -> Unit,
    onRequestOperation: (String) -> Unit,
    onFetchOperator: () -> Unit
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
                Text("DAI · Proyecto base", style = MaterialTheme.typography.labelMedium)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text("Operador", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(
                            onClick = onFetchOperator,
                            enabled = !state.operatorLoading
                        ) { Text("Consultar operador") }
                        if (state.operatorLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(state.operatorMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = state.search, onValueChange = onSearchChange,
                    label = { Text("Buscar por nombre o ID") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Button(
                    onClick = onRefresh, enabled = !state.refreshing,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Actualizar") }
                if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                FleetStatusText(state)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.filter == RobotFilter.ALL,
                        onClick = { onFilterChange(RobotFilter.ALL) },
                        label = { Text("Todos (${state.totalCount})") })
                    FilterChip(
                        selected = state.filter == RobotFilter.CRITICAL,
                        onClick = { onFilterChange(RobotFilter.CRITICAL) },
                        label = { Text("Críticos (${state.criticalCount})") })
                }
            }
            val visible = state.visibleRobots
            item { Text("Robots: ${visible.size}", style = MaterialTheme.typography.titleMedium) }
            if (visible.isEmpty() && state.totalCount > 0) {
                item {
                    val text = if (state.filter == RobotFilter.CRITICAL && state.search.isEmpty())
                        "Ningún robot crítico." else "Ningún robot coincide con el filtro."
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(visible, key = { it.robot.id }) { item ->
                RobotCard(item, onOperation = { onRequestOperation(item.robot.id) })
            }
        }
    }
}

@Composable
private fun FleetStatusText(state: RobotUiState) {
    val synced = state.lastSyncAt?.let {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(it))
    }
    val (text, isError) = when (state.fleetStatus) {
        FleetStatus.LOADING -> "Cargando flota..." to false
        FleetStatus.EMPTY -> "Flota vacía (confirmado a las $synced)." +
                (state.error?.let { "\nNo se pudo actualizar: $it" } ?: "") to (state.error != null)

        FleetStatus.ERROR_NO_DATA -> "Error: ${state.error}. No hay datos almacenados." to true
        FleetStatus.ERROR_WITH_DATA -> "No se pudo actualizar: ${state.error}.\n" +
                "Mostrando datos almacenados de las $synced." to true

        FleetStatus.CONTENT -> "Última actualización: $synced" to false
    }
    Text(
        text, style = MaterialTheme.typography.bodyMedium,
        color = if (isError) MaterialTheme.colorScheme.error else Color.Unspecified
    )
}
