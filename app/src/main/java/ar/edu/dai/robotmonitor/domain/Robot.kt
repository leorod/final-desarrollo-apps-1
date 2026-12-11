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

enum class FailureReason { HTTP, TIMEOUT, NETWORK, INVALID_DATA }

sealed interface RefreshResult {
    data object Success : RefreshResult
    data class Failure(val reason: FailureReason, val detail: String? = null) : RefreshResult
}
