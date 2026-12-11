package ar.edu.dai.robotmonitor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.domain.FailureReason
import ar.edu.dai.robotmonitor.domain.RefreshResult
import ar.edu.dai.robotmonitor.domain.Robot
import ar.edu.dai.robotmonitor.domain.RobotFilter
import ar.edu.dai.robotmonitor.domain.filterRobots
import ar.edu.dai.robotmonitor.domain.isCritical
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class FleetStatus {
    LOADING,          // Carga inicial, nunca hubo una sincronización exitosa.
    EMPTY,            // Flota vacía confirmada por una consulta exitosa.
    ERROR_NO_DATA,    // La consulta falló y no hay datos almacenados.
    ERROR_WITH_DATA,  // La consulta falló, se muestran los últimos datos válidos.
    CONTENT           // Datos almacenados, sin error.
}

data class RobotUiState(
    val robots: List<Robot> = emptyList(),
    val fleetStatus: FleetStatus = FleetStatus.LOADING,
    val refreshing: Boolean = true,
    val error: String? = null,
    val lastSyncAt: Long? = null,
    val result: String = "Sin solicitudes",
    val search: String = "",
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta",
    val filter: RobotFilter = RobotFilter.ALL,
    val visibleRobots: List<Robot> = emptyList(),
    val totalCount: Int = 0,
    val criticalCount: Int = 0
)

class RobotViewModel(private val repository: RobotRepository) : ViewModel() {

    private sealed interface Sync {
        data object Idle : Sync
        data object Loading : Sync
        data class Failed(val message: String) : Sync
    }

    private data class Local(
        val result: String = "Sin solicitudes",
        val search: String = "",
        val filter: RobotFilter = RobotFilter.ALL,
        val operatorLoading: Boolean = false,
        val operatorMessage: String = "Sin consulta"
    )

    private val sync = MutableStateFlow<Sync>(Sync.Idle)
    private val local = MutableStateFlow(Local())

    val state: StateFlow<RobotUiState> = combine(
        repository.observeRobots(), repository.observeLastSync(), sync, local
    ) { robots, lastSync, sync, local ->
        val error = (sync as? Sync.Failed)?.message
        val status = when {
            robots.isNotEmpty() -> if (error != null) FleetStatus.ERROR_WITH_DATA else FleetStatus.CONTENT
            lastSync != null -> FleetStatus.EMPTY
            error != null -> FleetStatus.ERROR_NO_DATA
            else -> FleetStatus.LOADING
        }
        RobotUiState(
            robots = robots, fleetStatus = status, refreshing = sync is Sync.Loading,
            error = error, lastSyncAt = lastSync, result = local.result, search = local.search,
            operatorLoading = local.operatorLoading, operatorMessage = local.operatorMessage,
            filter = local.filter,
            visibleRobots = filterRobots(robots, local.filter, local.search),
            totalCount = robots.size, criticalCount = robots.count { it.isCritical }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RobotUiState())

    // Carga inicial: una sola vez por vida del ViewModel, no por recomposición ni rotación.
    init { refresh() }

    fun refresh() {
        if (sync.value is Sync.Loading) return
        sync.value = Sync.Loading
        viewModelScope.launch {
            sync.value = try {
                when (val result = repository.refresh()) {
                    RefreshResult.Success -> Sync.Idle
                    is RefreshResult.Failure -> Sync.Failed(result.describe())
                }
            } catch (e: CancellationException) {
                sync.value = Sync.Idle
                throw e
            }
        }
    }

    fun onSearchChange(value: String) = local.update { it.copy(search = value) }

    fun onFilterChange(filter: RobotFilter) = local.update { it.copy(filter = filter) }

    fun requestOperation(id: String) {
        viewModelScope.launch {
            local.update { it.copy(result = "Enviando solicitud...") }
            val text = try {
                if (repository.requestOperation(id).accepted) "Operación completada" else "Solicitud rechazada"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Solicitud rechazada"
            }
            local.update { it.copy(result = text) }
        }
    }

    fun fetchOperator() {
        if (local.value.operatorLoading) return
        local.update { it.copy(operatorLoading = true, operatorMessage = "Consultando operador...") }
        viewModelScope.launch {
            val text = try {
                val info = repository.fetchOperator()
                "${info.origin}: ${info.operator.name} (${info.operator.username})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "No se pudo consultar el operador."
            }
            local.update { it.copy(operatorLoading = false, operatorMessage = text) }
        }
    }

    private fun RefreshResult.Failure.describe(): String = when (reason) {
        FailureReason.HTTP -> "Error HTTP $detail"
        FailureReason.TIMEOUT -> "Tiempo de espera agotado"
        FailureReason.NETWORK -> "Error de comunicación" + (detail?.let { ": $it" } ?: "")
        FailureReason.INVALID_DATA -> "Respuesta inválida" + (detail?.let { ": $it" } ?: "")
    }

    class Factory(private val repository: RobotRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = RobotViewModel(repository) as T
    }
}
