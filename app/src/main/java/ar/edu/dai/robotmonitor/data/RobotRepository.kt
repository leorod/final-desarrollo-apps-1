package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.domain.FailureReason
import ar.edu.dai.robotmonitor.domain.RefreshResult
import ar.edu.dai.robotmonitor.domain.Robot
import ar.edu.dai.robotmonitor.local.RobotDao
import ar.edu.dai.robotmonitor.local.RobotEntity
import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.OperationReply
import ar.edu.dai.robotmonitor.remote.OperatorDto
import ar.edu.dai.robotmonitor.remote.RobotDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import retrofit2.HttpException
import java.io.InterruptedIOException

/** Resultado de la consulta auxiliar de operador, con su origen explícito. */
data class OperatorInfo(val origin: String, val operator: OperatorDto)

/**
 * Único punto de acceso a datos. Room es la fuente de verdad observable de la flota;
 * la red solo alimenta la base mediante [refresh].
 */
class RobotRepository(
    private val client: ApiClient,
    private val dao: RobotDao,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    fun observeRobots(): Flow<List<Robot>> = dao.observarTodos().map { list -> list.map { it.toDomain() } }

    /** Instante de la última sincronización exitosa, o null si nunca hubo una. */
    fun observeLastSync(): Flow<Long?> = dao.observarUltimaSync()

    /**
     * Consulta la flota completa y reemplaza la base atómicamente.
     * Ante cualquier fallo la base queda intacta (última información válida).
     */
    suspend fun refresh(): RefreshResult {
        val robots = try {
            client.api.obtenerRobots()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return e.toFailure()
        }
        return try {
            dao.reemplazarFlota(robots.map { it.toEntity() }, now())
            RefreshResult.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RefreshResult.Failure(FailureReason.INVALID_DATA, e.message)
        }
    }

    suspend fun requestOperation(id: String): OperationReply = client.api.solicitarOperacion(id)

    suspend fun fetchOperator(): OperatorInfo {
        val public = client.operatorSource() == OperatorSource.PUBLIC
        val api = if (public) client.publicOperator else client.mockOperator
        return OperatorInfo(if (public) "HTTPS público" else "Mock local", api.consultarOperador())
    }

    private fun Exception.toFailure(): RefreshResult.Failure = when (this) {
        is HttpException -> RefreshResult.Failure(FailureReason.HTTP, code().toString())
        is InterruptedIOException -> RefreshResult.Failure(FailureReason.TIMEOUT)
        is java.io.IOException -> RefreshResult.Failure(FailureReason.NETWORK, message)
        else -> RefreshResult.Failure(FailureReason.INVALID_DATA, message)
    }
}

private fun RobotDto.toEntity() = RobotEntity(id, name, sector, battery, status, updatedAt)
private fun RobotEntity.toDomain() = Robot(id, name, sector, battery, status, updatedAt)
