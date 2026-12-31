package dev.venice.relay.rtc

import android.content.Context
import org.webrtc.CapturerObserver
import org.webrtc.JavaI420Buffer
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoFrame
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * M1 stand-in for MediaProjection. Generates a moving YUV gradient so the whole
 * capture -> encode -> transport -> render path is proven before real screen capture lands in M2.
 */
class DummyCapturer : VideoCapturer {

    private lateinit var observer: CapturerObserver
    private var pool: ScheduledExecutorService? = null
    private var width = 540
    private var height = 960
    private var fps = 15
    private var frameIndex = 0
    private var running = false

    override fun initialize(helper: SurfaceTextureHelper?, context: Context?, observer: CapturerObserver) {
        this.observer = observer
    }

    override fun startCapture(w: Int, h: Int, f: Int) {
        if (running) return
        width = w and 0x7FFFE
        height = h and 0x7FFFE
        fps = f.coerceIn(1, 30)
        running = true
        observer.onCapturerStarted(true)
        pool = Executors.newSingleThreadScheduledExecutor().also { exec ->
            exec.scheduleAtFixedRate(
                { runCatching { emit() } },
                0L,
                (1000L / fps),
                TimeUnit.MILLISECONDS
            )
        }
    }

    override fun stopCapture() {
        running = false
        pool?.shutdownNow()
        pool = null
        observer.onCapturerStopped()
    }

    override fun changeCaptureFormat(w: Int, h: Int, f: Int) {
        stopCapture()
        startCapture(w, h, f)
    }

    override fun isScreencast(): Boolean = false
    override fun dispose() { if (running) stopCapture() }

    private fun emit() {
        val buffer = JavaI420Buffer.allocate(width, height)
        val y = buffer.dataY
        val u = buffer.dataU
        val v = buffer.dataV
        val stride = buffer.strideY
        val band = (frameIndex * 9) % (width + 240) - 120

        for (row in 0 until height) {
            val base = row * stride
            val shade = 40 + (row * 60 / height)
            for (col in 0 until width) {
                y.put(base + col, if (kotlin.math.abs(col - band) < 70) 205 else shade.toByte())
            }
        }
        for (i in 0 until buffer.dataUSize()) { u.put(i, 128.toByte()); v.put(i, 128.toByte()) }

        val frame = VideoFrame(buffer, 0, System.nanoTime() / 1000)
        observer.onFrameCaptured(frame)
        frame.release()
        buffer.release()
        frameIndex++
    }
}
