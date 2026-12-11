package ar.edu.dai.robotmonitor.domain

const val MIN_OPERATION_BATTERY = 20
const val MAX_TELEMETRY_AGE_MS = 30_000L

sealed interface BlockReason {
    data class NotIdle(val status: String) : BlockReason
    data class LowBattery(val battery: Int) : BlockReason
    data class StaleTelemetry(val ageSeconds: Long) : BlockReason
    data object InProgress : BlockReason
    data object RobotNotFound : BlockReason
}

sealed interface OperationValidation {
    data object Allowed : OperationValidation
    data class Denied(val reasons: List<BlockReason>) : OperationValidation
}

/**
 * Regla única de validación, usada tanto para habilitar el botón como al procesar la acción.
 * Se permite solo si: IDLE, batería >= 20%, telemetría con antigüedad <= 30 s
 * (desde updatedAt) y sin solicitud en curso para ese robot.
 */
fun validateOperation(robot: Robot, now: Long, inProgress: Boolean): OperationValidation {
    val reasons = buildList {
        if (robot.status != "IDLE") add(BlockReason.NotIdle(robot.status))
        if (robot.battery < MIN_OPERATION_BATTERY) add(BlockReason.LowBattery(robot.battery))
        val ageMs = (now - robot.updatedAt).coerceAtLeast(0)
        if (ageMs > MAX_TELEMETRY_AGE_MS) add(BlockReason.StaleTelemetry((ageMs + 999) / 1000))
        if (inProgress) add(BlockReason.InProgress)
    }
    return if (reasons.isEmpty()) OperationValidation.Allowed else OperationValidation.Denied(reasons)
}

/** Resultado de comunicarse con el gateway. Aceptar no demuestra ejecución física. */
sealed interface OperationOutcome {
    data class Accepted(val detail: String) : OperationOutcome
    data class Rejected(val detail: String) : OperationOutcome
    data class Unknown(val reason: FailureReason, val detail: String?) : OperationOutcome
}

/** Estado de la solicitud de un robot, conservado en el ViewModel. */
sealed interface OperationStatus {
    data object InProgress : OperationStatus
    data class Accepted(val detail: String) : OperationStatus
    data class Rejected(val detail: String) : OperationStatus
    data class Unknown(val reason: FailureReason, val detail: String?) : OperationStatus
    data class Blocked(val reasons: List<BlockReason>) : OperationStatus
}
