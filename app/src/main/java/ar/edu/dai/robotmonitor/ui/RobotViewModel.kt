package ar.edu.dai.robotmonitor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.domain.BlockReason
import ar.edu.dai.robotmonitor.domain.OperationOutcome
import ar.edu.dai.robotmonitor.domain.OperationStatus
import ar.edu.dai.robotmonitor.domain.OperationValidation
import ar.edu.dai.robotmonitor.domain.RefreshResult
import ar.edu.dai.robotmonitor.domain.Robot
import ar.edu.dai.robotmonitor.domain.RobotFilter
import ar.edu.dai.robotmonitor.domain.filterRobots
import ar.edu.dai.robotmonitor.domain.isCritical
import ar.edu.dai.robotmonitor.domain.validateOperation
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

enum class FleetStatus {
    LOADING,          // Carga inicial, nunca hubo una sincronización exitosa.
    EMPTY,            // Flota vacía confirmada por una consulta exitosa.
    ERROR_NO_DATA,    // La consulta falló y no hay datos almacenados.
    ERROR_WITH_DATA,  // La consulta falló, se muestran los últimos datos válidos.
    CONTENT           // Datos almacenados, sin error.
}

/** Robot listo para dibujar: incluye si puede solicitarse una operación y el estado de la solicitud. */
data class RobotItem(
    val robot: Robot,
    val ageSeconds: Long,
    val validation: OperationValidation,
    val operation: OperationStatus?
)

data class RobotUiState(
    val robots: List<Robot> = emptyList(),
    val fleetStatus: FleetStatus = FleetStatus.LOADING,
    val refreshing: Boolean = true,
    val error: String? = null,
    val lastSyncAt: Long? = null,
    val search: String = "",
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta",
    val filter: RobotFilter = RobotFilter.ALL,
    val visibleRobots: List<RobotItem> = emptyList(),
    val totalCount: Int = 0,
    val criticalCount: Int = 0
)

class RobotViewModel(
    private val repository: RobotRepository,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private sealed interface Sync {
        data object Idle : Sync
        data object Loading : Sync
        data class Failed(val message: String) : Sync
    }

    private data class Local(
        val search: String = "",
        val filter: RobotFilter = RobotFilter.ALL,
        val operatorLoading: Boolean = false,
        val operatorMessage: String = "Sin consulta",
        val operations: Map<String, OperationStatus> = emptyMap()
    )

    private val sync = MutableStateFlow<Sync>(Sync.Idle)
    private val local = MutableStateFlow(Local())

    // Reloj de 1 s mientras la UI está suscrita: la antigüedad de la telemetría cambia con el
    // tiempo aunque no cambien los datos, y la habilitación del botón debe reflejarlo.
    private val ticker = flow {
        while (true) {
            emit(clock()); delay(1_000)
        }
    }

    val state: StateFlow<RobotUiState> = combine(
        repository.observeRobots(), repository.observeLastSync(), sync, local, ticker
    ) { robots, lastSync, sync, local, now ->
        val error = (sync as? Sync.Failed)?.message
        val status = when {
            robots.isNotEmpty() -> if (error != null) FleetStatus.ERROR_WITH_DATA else FleetStatus.CONTENT
            lastSync != null -> FleetStatus.EMPTY
            error != null -> FleetStatus.ERROR_NO_DATA
            else -> FleetStatus.LOADING
        }
        val items = filterRobots(robots, local.filter, local.search).map { robot ->
            val operation = local.operations[robot.id]
            RobotItem(
                robot = robot,
                ageSeconds = ((now - robot.updatedAt) / 1000L).coerceAtLeast(0),
                validation = validateOperation(
                    robot,
                    now,
                    inProgress = operation is OperationStatus.InProgress
                ),
                operation = operation
            )
        }
        RobotUiState(
            robots = robots,
            fleetStatus = status,
            refreshing = sync is Sync.Loading,
            error = error,
            lastSyncAt = lastSync,
            search = local.search,
            operatorLoading = local.operatorLoading,
            operatorMessage = local.operatorMessage,
            filter = local.filter,
            visibleRobots = items,
            totalCount = robots.size,
            criticalCount = robots.count { it.isCritical }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RobotUiState())

    // Carga inicial: una sola vez por vida del ViewModel, no por recomposición ni rotación.
    init {
        refresh()
    }

    fun refresh() {
        if (sync.value is Sync.Loading) return
        sync.value = Sync.Loading
        viewModelScope.launch {
            sync.value = try {
                when (val result = repository.refresh()) {
                    RefreshResult.Success -> Sync.Idle
                    is RefreshResult.Failure -> Sync.Failed(
                        describeFailure(
                            result.reason,
                            result.detail
                        )
                    )
                }
            } catch (e: CancellationException) {
                sync.value = Sync.Idle
                throw e
            }
        }
    }

    fun onSearchChange(value: String) = local.update { it.copy(search = value) }

    fun onFilterChange(filter: RobotFilter) = local.update { it.copy(filter = filter) }

    /**
     * Procesa la acción de solicitar una operación. La validación se repite acá, contra la
     * última versión almacenada del robot, sin depender de que el botón estuviera habilitado.
     * Solo se envía cuando el usuario lo pide: nunca se reenvía automáticamente.
     */
    fun requestOperation(id: String) {
        // Reserva atómica: evita duplicados aunque lleguen dos acciones seguidas.
        var reserved = false
        local.update { current ->
            reserved = current.operations[id] !is OperationStatus.InProgress
            if (reserved) current.copy(operations = current.operations + (id to OperationStatus.InProgress))
            else current
        }
        if (!reserved) return

        viewModelScope.launch {
            val status = run {
                val robot = repository.getRobot(id)
                val validation = if (robot == null) {
                    OperationValidation.Denied(listOf(BlockReason.RobotNotFound))
                } else {
                    validateOperation(robot, clock(), inProgress = false)
                }
                if (validation is OperationValidation.Denied) {
                    OperationStatus.Blocked(validation.reasons)
                } else when (val outcome = repository.requestOperation(id)) {
                    is OperationOutcome.Accepted -> OperationStatus.Accepted(outcome.detail)
                    is OperationOutcome.Rejected -> OperationStatus.Rejected(outcome.detail)
                    is OperationOutcome.Unknown -> OperationStatus.Unknown(
                        outcome.reason,
                        outcome.detail
                    )
                }
            }
            local.update { it.copy(operations = it.operations + (id to status)) }
        }
    }

    fun fetchOperator() {
        if (local.value.operatorLoading) return
        local.update {
            it.copy(
                operatorLoading = true,
                operatorMessage = "Consultando operador..."
            )
        }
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

    class Factory(private val repository: RobotRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            RobotViewModel(repository) as T
    }
}
