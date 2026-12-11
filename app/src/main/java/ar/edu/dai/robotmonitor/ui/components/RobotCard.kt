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
import androidx.compose.ui.unit.dp
import ar.edu.dai.robotmonitor.domain.Robot
import ar.edu.dai.robotmonitor.domain.isCritical

@Composable
fun RobotCard(robot: Robot, onOperation: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${robot.id} · ${robot.name}", style = MaterialTheme.typography.titleMedium)
            if (robot.isCritical) {
                Text("CRÍTICO", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error)
            }
            Text("Sector: ${robot.sector}")
            Text("Batería: ${robot.battery}% · Estado: ${robot.status}")
            LinearProgressIndicator(progress = (robot.battery / 100f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth())
            val seconds = ((System.currentTimeMillis() - robot.updatedAt) / 1000L).coerceAtLeast(0)
            Text("Antigüedad al renderizar: ${seconds}s", style = MaterialTheme.typography.bodySmall)
            Button(onClick = onOperation, modifier = Modifier.fillMaxWidth()) {
                Text("Solicitar operación")
            }
        }
    }
}
