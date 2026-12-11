package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.OperationReply
import ar.edu.dai.robotmonitor.remote.OperatorDto
import ar.edu.dai.robotmonitor.remote.RobotDto

/** Resultado de la consulta auxiliar de operador, con su origen explícito. */
data class OperatorInfo(val origin: String, val operator: OperatorDto)

/**
 * Único punto de acceso a datos. La UI y el ViewModel no conocen Retrofit ni el mock.
 * Los errores se propagan como excepciones para que el ViewModel decida cómo representarlos.
 */
class RobotRepository(private val client: ApiClient) {

    suspend fun fetchRobots(): List<RobotDto> = client.api.obtenerRobots()

    suspend fun requestOperation(id: String): OperationReply = client.api.solicitarOperacion(id)

    suspend fun fetchOperator(): OperatorInfo {
        val public = client.operatorSource() == OperatorSource.PUBLIC
        val api = if (public) client.publicOperator else client.mockOperator
        return OperatorInfo(if (public) "HTTPS público" else "Mock local", api.consultarOperador())
    }
}
