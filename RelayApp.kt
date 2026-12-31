package dev.venice.relay

import android.app.Application
import org.webrtc.PeerConnectionFactory
import org.webrtc.initialization.Options

class RelayApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(this)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
    }
}
