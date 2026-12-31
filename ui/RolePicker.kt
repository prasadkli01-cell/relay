package dev.venice.relay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.venice.relay.data.Role
import dev.venice.relay.ui.theme.*

@Composable
fun RolePicker(lastRole: Role?, onPick: (Role) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Ink0).padding(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).background(Violet, RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(7.dp))
            Text("relay", color = PaperDim, style = RelayType.labelSmall)
        }
        Spacer(Modifier.height(34.dp))
        Text("Choose role", color = Paper, style = RelayType.titleLarge)
        Spacer(Modifier.height(5.dp))
        Text("Same app on both phones", color = PaperDim, style = RelayType.labelSmall)
        Spacer(Modifier.height(20.dp))

        RoleCard(
            title = "Share this device",
            sub = "Let another phone control",
            active = lastRole == Role.HOST,
            accent = Violet
        ) { onPick(Role.HOST) }

        Spacer(Modifier.height(10.dp))

        RoleCard(
            title = "Control a device",
            sub = "Find a phone on this network",
            active = lastRole == Role.CONTROLLER,
            accent = PaperDim
        ) { onPick(Role.CONTROLLER) }

        Spacer(Modifier.weight(1f))
        Text(
            lastRole?.let { "Last used: ${it.name.lowercase()}" } ?: "No role chosen yet",
            color = PaperFaint,
            style = RelayType.labelSmall
        )
    }
}

@Composable
private fun RoleCard(title: String, sub: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (active) Color(0xFF1B1930) else Ink1, RoundedCornerShape(13.dp))
            .border(1.dp, if (active) accent else Ink3, RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(27.dp).background(if (active) Color(0x337C5CFF) else Ink2, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(7.dp).background(if (active) VioletSoft else PaperDim, RoundedCornerShape(4.dp)))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Paper, style = RelayType.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = PaperDim, style = RelayType.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
