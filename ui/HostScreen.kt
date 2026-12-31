package dev.venice.relay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.venice.relay.ui.theme.*

@Composable
fun HostScreen(
    code: String,
    state: String,
    peerName: String?,
    latencyMs: Long?,
    onStop: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Ink0).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Hosting", color = Paper, style = RelayType.titleLarge)
            Pill(if (peerName != null) "live" else "waiting", if (peerName != null) Live else Warn)
        }
        Spacer(Modifier.height(18.dp))
        Text("Pairing code", color = PaperDim, style = RelayType.labelSmall)
        Text(
            code,
            color = Paper,
            fontFamily = FontFamily.Monospace,
            fontSize = 26.sp,
            letterSpacing = 5.sp
        )
        Spacer(Modifier.height(6.dp))
        Text("On the other phone: Control a device, then pick this one.", color = PaperFaint, style = RelayType.labelSmall)
        Spacer(Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Stat("state", state)
            Stat("rtt", latencyMs?.let { "${it}ms" } ?: "—")
            Stat("peer", peerName ?: "—")
        }

        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().background(deadTint, RoundedCornerShape(11.dp))
                .border(1.dp, Dead.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) { Text("Stop sharing", color = Dead, style = RelayType.bodyMedium) }
    }
}

private val deadTint = Dead.copy(alpha = 0.10f)

@Composable
fun Stat(label: String, value: String) {
    Column(
        Modifier.background(Ink1, RoundedCornerShape(9.dp)).border(1.dp, Ink3, RoundedCornerShape(9.dp)).padding(8.dp)
    ) {
        Text(value, color = Paper, style = RelayType.bodyMedium)
        Text(label, color = PaperFaint, style = RelayType.labelSmall)
    }
}

@Composable
fun Pill(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier.background(color.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) { Text(text, color = color, style = RelayType.labelSmall) }
}
