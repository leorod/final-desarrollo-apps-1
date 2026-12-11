package ar.edu.dai.robotmonitor.domain

/** Modelo de dominio de la flota. La UI no depende de DTOs ni de entidades de Room. */
data class Robot(
    val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long // Epoch ms; instante de generación de la muestra.
)

const val CRITICAL_BATTERY_THRESHOLD = 20

/** Crítico: estado ERROR o batería estrictamente inferior al umbral. */
val Robot.isCritical: Boolean
    get() = status == "ERROR" || battery < CRITICAL_BATTERY_THRESHOLD

enum class RobotFilter { ALL, CRITICAL }

/** Filtro de criticidad más búsqueda por nombre o ID. Función pura. */
fun filterRobots(robots: List<Robot>, filter: RobotFilter, query: String): List<Robot> =
    robots.filter { robot ->
        (filter == RobotFilter.ALL || robot.isCritical) &&
            (robot.name.contains(query, ignoreCase = true) || robot.id.contains(query, ignoreCase = true))
    }

enum class FailureReason { HTTP, TIMEOUT, NETWORK, INVALID_DATA }

sealed interface RefreshResult {
    data object Success : RefreshResult
    data class Failure(val reason: FailureReason, val detail: String? = null) : RefreshResult
}
