package ar.edu.dai.robotmonitor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import ar.edu.dai.robotmonitor.domain.BlockReason
import ar.edu.dai.robotmonitor.domain.OperationStatus
import ar.edu.dai.robotmonitor.domain.OperationValidation
import ar.edu.dai.robotmonitor.domain.isCritical
import ar.edu.dai.robotmonitor.ui.RobotItem
import ar.edu.dai.robotmonitor.ui.describeFailure

@Composable
fun RobotCard(item: RobotItem, onOperation: () -> Unit) {
    val robot = item.robot
    val denied = item.validation as? OperationValidation.Denied
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${robot.id} · ${robot.name}", style = MaterialTheme.typography.titleMedium)
            if (robot.isCritical) {
                Text(
                    "CRÍTICO", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text("Sector: ${robot.sector}")
            Text("Batería: ${robot.battery}% · Estado: ${robot.status}")
            LinearProgressIndicator(
                progress = (robot.battery / 100f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Antigüedad de telemetría: ${item.ageSeconds}s",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = onOperation,
                enabled = denied == null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Solicitar operación")
            }
            // Motivo por el que no se puede solicitar (la solicitud en curso se informa abajo).
            if (denied != null && item.operation !is OperationStatus.InProgress) {
                Text(
                    "No disponible: " + denied.reasons.joinToString("; ") { it.text() },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            item.operation?.let { OperationStatusText(it) }
        }
    }
}

@Composable
private fun OperationStatusText(status: OperationStatus) {
    val error = MaterialTheme.colorScheme.error
    val (text, color) = when (status) {
        OperationStatus.InProgress -> "Solicitud en curso…" to Color.Unspecified
        is OperationStatus.Accepted -> "Aceptada por el gateway (${status.detail}). " +
                "Esto no confirma la ejecución física." to Color.Unspecified

        is OperationStatus.Rejected -> "Rechazada explícitamente: ${status.detail}" to error
        is OperationStatus.Unknown -> "Resultado desconocido: ${
            describeFailure(
                status.reason,
                status.detail
            )
        }. " +
                "No se sabe si el gateway la recibió; no se reenvía automáticamente." to error

        is OperationStatus.Blocked -> "Solicitud no enviada: " +
                status.reasons.joinToString("; ") { it.text() } to error
    }
    if (status == OperationStatus.InProgress) LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
}

private fun BlockReason.text(): String = when (this) {
    is BlockReason.NotIdle -> "el robot no está en IDLE (estado: $status)"
    is BlockReason.LowBattery -> "batería baja ($battery% < 20%)"
    is BlockReason.StaleTelemetry -> "telemetría desactualizada (${ageSeconds}s > 30s)"
    BlockReason.InProgress -> "ya hay una solicitud en curso"
    BlockReason.RobotNotFound -> "el robot ya no está en la flota"
}
