package dev.venice.relay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.venice.relay.net.Peer
import dev.venice.relay.ui.theme.*
import org.webrtc.SurfaceViewRenderer

@Composable
fun DiscoverList(peers: List<Peer>, manualIp: String, onManualIp: (String) -> Unit, onPick: (Peer) -> Unit, onConnectIp: (String) -> Unit) {
    Column(Modifier.fillMaxSize().background(Ink0).padding(20.dp)) {
        Text("Nearby devices", color = Paper, style = RelayType.titleLarge)
        Text("Same WiFi required. mDNS block aanel IP manually iduka.", color = PaperDim, style = RelayType.labelSmall)
        Spacer(Modifier.height(16.dp))

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(peers) { peer ->
                Row(
                    Modifier.fillMaxWidth().background(Ink1, RoundedCornerShape(12.dp))
                        .clickable { onPick(peer) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(peer.name, color = Paper, style = RelayType.bodyMedium)
                        Text("${peer.host}:${peer.port}", color = PaperFaint, style = RelayType.labelSmall)
                    }
                    Pill("connect", Violet)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = manualIp,
                onValueChange = onManualIp,
                singleLine = true,
                textStyle = TextStyle(color = Paper),
                modifier = Modifier.weight(1f).background(Ink1, RoundedCornerShape(10.dp)).padding(12.dp)
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.background(Violet, RoundedCornerShape(10.dp)).clickable { onConnectIp(manualIp) }.padding(12.dp)) {
                Text("Go", color = Ink0, style = RelayType.bodyMedium)
            }
        }
    }
}

@Composable
fun RemoteViewport(renderer: SurfaceViewRenderer?, state: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Ink0)) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(state, if (state == "connected") Live else Warn)
            Spacer(Modifier.weight(1f))
            Text("disconnect", color = Dead, style = RelayType.labelSmall, modifier = Modifier.clickable(onClick = onBack))
        }
        Box(Modifier.fillMaxSize().padding(8.dp)) {
            if (renderer != null) {
                AndroidView(factory = { renderer }, modifier = Modifier.fillMaxSize())
            } else {
                Text("waiting for video…", color = PaperDim, style = RelayType.labelSmall)
            }
        }
    }
}
