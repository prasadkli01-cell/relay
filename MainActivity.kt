package dev.venice.relay

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import dev.venice.relay.data.Role
import dev.venice.relay.data.RoleStore
import dev.venice.relay.net.LanDiscovery
import dev.venice.relay.net.Msg
import dev.venice.relay.net.Peer
import dev.venice.relay.net.SignalLink
import dev.venice.relay.rtc.WebRtcSession
import dev.venice.relay.ui.*
import dev.venice.relay.ui.theme.RelayTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.net.ServerSocket
import kotlin.random.Random

sealed interface Screen {
    data object Picker : Screen
    data object Host : Screen
    data object Discover : Screen
    data object Remote : Screen
}

class MainActivity : ComponentActivity() {

    private val roleStore by lazy { RoleStore(this) }
    private val discovery by lazy { LanDiscovery(this) }
    private val egl by lazy { EglBase.create() }

    private var screen by mutableStateOf<Screen>(Screen.Picker)
    private var lastRole by mutableStateOf<Role?>(null)
    private var session by mutableStateOf<WebRtcSession?>(null)
    private var link by mutableStateOf<SignalLink?>(null)
    private var server: ServerSocket? = null
    private var linkJob: Job? = null

    private var code by mutableStateOf("")
    private var state by mutableStateOf("idle")
    private var peerName by mutableStateOf<String?>(null)
    private var rtt by mutableStateOf<Long?>(null)
    private var peers by mutableStateOf<List<Peer>>(emptyList())
    private var manualIp by mutableStateOf("")
    private var renderer by mutableStateOf<SurfaceViewRenderer?>(null)

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)

        setContent {
            RelayTheme {
                LaunchedEffect(Unit) { roleStore.lastRole.collect { lastRole = it } }
                when (val s = screen) {
                    Screen.Picker -> RolePicker(lastRole) { pick(it) }
                    Screen.Host -> HostScreen(code, state, peerName, rtt) { teardown() }
                    Screen.Discover -> DiscoverList(peers, manualIp, { manualIp = it }, { peer -> connect(peer.host, peer.port) }) {
                        val ip = manualIp.substringBefore(':')
                        val port = manualIp.substringAfter(':', "47474").toIntOrNull() ?: 47474
                        connect(ip, port)
                    }
                    Screen.Remote -> RemoteViewport(renderer, state) { teardown() }
                }
            }
        }
    }

    private fun pick(role: Role) {
        lifecycleScope.launch { roleStore.save(role) }
        when (role) {
            Role.HOST -> startHost()
            Role.CONTROLLER -> { screen = Screen.Discover; collectPeers() }
        }
    }

    private fun collectPeers() {
        lifecycleScope.launch {
            discovery.discover().collect { peer ->
                if (peers.none { it.host == peer.host && it.port == peer.port }) peers = peers + peer
            }
        }
    }

    private fun startHost() {
        state = "starting"
        screen = Screen.Host
        code = (1..6).joinToString("") { Random.nextInt(10).toString() }
        lifecycleScope.launch {
            runCatching {
                val srv = ServerSocket(0)
                server = srv
                discovery.serverPort = srv.localPort
                discovery.advertise(Build.MODEL ?: "android", code, onReady = { state = "waiting" }, onFail = { state = it })
                state = "waiting"
                val l = SignalLink.accept(srv, lifecycleScope, ::onFrame, ::onLinkClosed)
                link = l
                state = "handshaking"
            }.onFailure { state = "error: ${it.message}" }
        }
    }

    private fun connect(host: String, port: Int) {
        screen = Screen.Remote
        state = "connecting"
        lifecycleScope.launch {
            runCatching {
                val l = SignalLink.connect(host, port, lifecycleScope, ::onFrame, ::onLinkClosed)
                link = l
                val s = newSession(isHost = false)
                s.createOffer()
            }.onFailure {
                state = "connect failed: ${it.message}"
            }
        }
    }

    private fun newSession(isHost: Boolean): WebRtcSession {
        val s = WebRtcSession(this, isHost, egl, object : WebRtcSession.Listener {
            override fun onLocalSdp(sdp: String) {
                val isOffer = sdp.startsWith("v=") && isHost
                link?.send(if (isHost) Msg.offer(sdp) else Msg.answer(sdp))
                if (isOffer) state = "offered"
            }
            override fun onLocalIce(candidate: String, mid: String, index: Int) {
                link?.send(Msg.ice(candidate, mid, index))
            }
            override fun onConnectionState(s2: PeerConnection.PeerConnectionState) {
                state = s2.name.lowercase()
            }
            override fun onRemoteVideo(track: VideoTrack) {
                renderer?.let { track.addSink(it) }
            }
            override fun onControl(text: String) {
                runCatching { rtt = JSONObject(text).optLong("rtt", 0) }
            }
            override fun onFatal(message: String) { state = message }
        })
        session = s
        s.start()
        if (!isHost) renderer = SurfaceViewRenderer(this).also { s.attachRenderer(it) }
        return s
    }

    private fun onFrame(frame: String) {
        runCatching {
            val json = JSONObject(frame)
            when (json.getString("t")) {
                Msg.OFFER -> {
                    val s = session ?: newSession(isHost = true)
                    s.acceptOffer(json.getString("sdp"))
                }
                Msg.ANSWER -> session?.acceptAnswer(json.getString("sdp"))
                Msg.ICE -> session?.addIce(json.getString("c"), json.getString("mid"), json.getInt("i"))
                Msg.BYE -> teardown()
            }
        }
    }

    private fun onLinkClosed(reason: String?) {
        if (reason != null) state = "closed: $reason"
    }

    private fun teardown() {
        runCatching { link?.send(Msg.bye()) }
        link?.close(); link = null
        session?.close(); session = null
        discovery.stopAdvertise()
        runCatching { server?.close() }; server = null
        peers = emptyList()
        peerName = null
        rtt = null
        state = "idle"
        screen = Screen.Picker
    }

    override fun onDestroy() {
        session?.close()
        link?.close()
        discovery.stopAdvertise()
        runCatching { server?.close() }
        super.onDestroy()
    }
}
