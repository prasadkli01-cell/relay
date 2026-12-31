package dev.venice.relay.rtc

import android.content.Context
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.nio.ByteBuffer

class WebRtcSession(
    private val context: Context,
    private val isHost: Boolean,
    private val eglBase: EglBase,
    private val listener: Listener
) {
    interface Listener {
        fun onLocalSdp(sdp: String)
        fun onLocalIce(candidate: String, mid: String, index: Int)
        fun onConnectionState(state: PeerConnection.PeerConnectionState)
        fun onRemoteVideo(track: VideoTrack)
        fun onControl(text: String)
        fun onFatal(message: String)
    }

    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var channel: DataChannel? = null
    private var capturer: DummyCapturer? = null
    private var source: VideoSource? = null
    private var helper: SurfaceTextureHelper? = null
    private var renderer: SurfaceViewRenderer? = null

    private val observer = object : PeerConnection.Observer {
        override fun onIceCandidate(c: IceCandidate) = listener.onLocalIce(c.sdp, c.sdpMid ?: "", c.sdpMLineIndex)
        override fun onConnectionChange(state: PeerConnection.PeerConnectionState) = listener.onConnectionState(state)
        override fun onDataChannel(dc: DataChannel) = bindChannel(dc)
        override fun onTrack(t: RtpTransceiver) {
            (t.receiver.track() as? VideoTrack)?.let { listener.onRemoteVideo(it) }
        }
        override fun onSignalingChange(s: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) = Unit
        override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) = Unit
        override fun onAddStream(s: MediaStream) = Unit
        override fun onRemoveStream(s: MediaStream) = Unit
        override fun onRenegotiationNeeded() = Unit
    }

    fun start() {
        val f = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
        factory = f

        val config = PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        pc = f.createPeerConnection(config, observer) ?: run {
            listener.onFatal("peer connection failed")
            return
        }

        if (isHost) {
            val c = DummyCapturer()
            capturer = c
            val st = SurfaceTextureHelper.create("relay-capture", eglBase.eglBaseContext)
            helper = st
            val vs = f.createVideoSource(false)
            source = vs
            c.initialize(st, context, vs.capturerObserver)
            c.startCapture(540, 960, 15)
            val track = f.createVideoTrack("screen", vs)
            pc?.addTrack(track, listOf("stream0"))
            bindChannel(pc!!.createDataChannel("control", DataChannel.Init().apply {
                ordered = false
                maxRetransmits = 0
            }))
            createOffer()
        }
    }

    fun attachRenderer(view: SurfaceViewRenderer) {
        renderer = view
        view.init(eglBase.eglBaseContext, null)
        view.setMirror(false)
        view.setEnableHardwareScaler(true)
    }

    fun sendControl(text: String) {
        channel?.send(DataChannel.Buffer(ByteBuffer.wrap(text.toByteArray()), false))
    }

    fun createOffer() {
        pc?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) {
                pc?.setLocalDescription(SimpleSdp, sdp)
                listener.onLocalSdp(sdp.description)
            }
            override fun onCreateFailure(err: String?) = listener.onFatal("offer: $err")
            override fun onSetSuccess() = Unit
            override fun onSetFailure(err: String?) = listener.onFatal("setLocal: $err")
        }, MediaConstraints())
    }

    fun acceptOffer(sdp: String) {
        val desc = SessionDescription(SessionDescription.Type.OFFER, sdp)
        pc?.setRemoteDescription(SimpleSdp, desc)
        pc?.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(answer: SessionDescription) {
                pc?.setLocalDescription(SimpleSdp, answer)
                listener.onLocalSdp(answer.description)
            }
            override fun onCreateFailure(err: String?) = listener.onFatal("answer: $err")
            override fun onSetSuccess() = Unit
            override fun onSetFailure(err: String?) = listener.onFatal("setRemote: $err")
        }, MediaConstraints())
    }

    fun acceptAnswer(sdp: String) {
        pc?.setRemoteDescription(SimpleSdp, SessionDescription(SessionDescription.Type.ANSWER, sdp))
    }

    fun addIce(candidate: String, mid: String, index: Int) {
        pc?.addIceCandidate(IceCandidate(mid, index, candidate))
    }

    private fun bindChannel(dc: DataChannel) {
        channel = dc
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(amount: Long) = Unit
            override fun onStateChange() = Unit
            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                listener.onControl(String(bytes, Charsets.UTF_8))
            }
        })
    }

    fun close() {
        runCatching { channel?.close() }
        runCatching { capturer?.stopCapture() }
        runCatching { source?.dispose() }
        runCatching { helper?.dispose() }
        runCatching { pc?.close() }
        runCatching { renderer?.release() }
        runCatching { factory?.dispose() }
        channel = null; capturer = null; source = null; helper = null; pc = null; factory = null
    }

    private object SimpleSdp : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(err: String?) = Unit
        override fun onSetFailure(err: String?) = Unit
    }
}
