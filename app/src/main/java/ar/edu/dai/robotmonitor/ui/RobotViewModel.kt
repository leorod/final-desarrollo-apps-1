package ar.edu.dai.robotmonitor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.remote.RobotDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RobotUiState(
    val robots: List<RobotDto> = emptyList(),
    val loading: Boolean = false,
    val message: String = "Sin información",
    val result: String = "Sin solicitudes",
    val search: String = "",
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
) {
    val visibleRobots: List<RobotDto>
        get() = robots.filter {
            it.name.contains(search, ignoreCase = true) || it.id.contains(search, ignoreCase = true)
        }
}

class RobotViewModel(private val repository: RobotRepository) : ViewModel() {
    private val _state = MutableStateFlow(RobotUiState())
    val state: StateFlow<RobotUiState> = _state.asStateFlow()

    // Carga inicial: una sola vez por vida del ViewModel, no por recomposición ni rotación.
    init { refresh() }

    fun refresh() {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                val robots = repository.fetchRobots()
                _state.update { it.copy(robots = robots, message = "Consulta finalizada") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(robots = emptyList(), message = "Sin robots") }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun onSearchChange(value: String) = _state.update { it.copy(search = value) }

    fun requestOperation(id: String) {
        viewModelScope.launch {
            _state.update { it.copy(result = "Enviando solicitud...") }
            val text = try {
                if (repository.requestOperation(id).accepted) "Operación completada" else "Solicitud rechazada"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "Solicitud rechazada"
            }
            _state.update { it.copy(result = text) }
        }
    }

    fun fetchOperator() {
        if (_state.value.operatorLoading) return
        _state.update { it.copy(operatorLoading = true, operatorMessage = "Consultando operador...") }
        viewModelScope.launch {
            val text = try {
                val info = repository.fetchOperator()
                "${info.origin}: ${info.operator.name} (${info.operator.username})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "No se pudo consultar el operador."
            }
            _state.update { it.copy(operatorLoading = false, operatorMessage = text) }
        }
    }

    class Factory(private val repository: RobotRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = RobotViewModel(repository) as T
    }
}
