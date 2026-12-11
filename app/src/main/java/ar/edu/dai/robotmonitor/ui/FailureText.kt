package ar.edu.dai.robotmonitor.ui

import ar.edu.dai.robotmonitor.domain.FailureReason

fun describeFailure(reason: FailureReason, detail: String?): String = when (reason) {
    FailureReason.HTTP -> "Error HTTP $detail"
    FailureReason.TIMEOUT -> "Tiempo de espera agotado"
    FailureReason.NETWORK -> "Error de comunicación" + (detail?.let { ": $it" } ?: "")
    FailureReason.INVALID_DATA -> "Respuesta inválida" + (detail?.let { ": $it" } ?: "")
}
