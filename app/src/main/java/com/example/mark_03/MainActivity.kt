package com.example.mark_03

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// Tracking-only adaptation of the original MARK-03 MainActivity.
class MainActivity : ComponentActivity() {
    private lateinit var face: WebView
    private lateinit var connect: Button
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val radio = Executors.newSingleThreadExecutor()
    private val writing = AtomicBoolean(false)
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .build()
    )
    private var cameraProvider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var cameraSession = 0
    private var resumed = false
    // Cancellation invalidates any in-flight RFCOMM connect on the radio thread.
    @Volatile private var generation = 0
    private var connecting = false
    @Volatile private var pendingSocket: BluetoothSocket? = null
    @Volatile private var socket: BluetoothSocket? = null
    private val serial = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) {
            if (resumed && analysis == null) startCamera()
        } else {
            message("Allow Camera in app settings to track a face")
        }
    }
    private val radioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) message("Nearby devices permission denied")
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        face = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.blockNetworkLoads = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest) = true
            }
            addJavascriptInterface(FaceBridge(), "FaceBridge")
            loadUrl("file:///android_asset/index.html")
        }
        connect = Button(this).apply {
            text = "Enable turns"
            isEnabled = false
            setOnClickListener {
                if (socket != null || connecting) disconnect()
                else if (Build.VERSION.SDK_INT >= 31 &&
                    checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                ) radioPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                else connectPaired()
            }
        }
        setContentView(FrameLayout(this).apply {
            addView(face)
            addView(connect, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        })
        if (!hasCameraPermission()) cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun hasCameraPermission() =
        checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override fun onResume() {
        super.onResume()
        resumed = true
        if (hasCameraPermission() && analysis == null) startCamera()
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    private fun startCamera() {
        val session = ++cameraSession
        var lastSendTime = 0L
        val future = ProcessCameraProvider.getInstance(this)
        val ui = ContextCompat.getMainExecutor(this)
        future.addListener({
            if (session != cameraSession || !resumed || !hasCameraPermission()) return@addListener
            val frames = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            frames.setAnalyzer(cameraExecutor) { proxy ->
                val image = proxy.image
                if (image == null) {
                    proxy.close()
                    return@setAnalyzer
                }
                val rotation = proxy.imageInfo.rotationDegrees
                val orientedWidth = if (rotation % 180 == 0) proxy.width else proxy.height
                // A failed submission has no completion callback to release the frame.
                val task = try {
                    detector.process(InputImage.fromMediaImage(image, rotation))
                } catch (_: RuntimeException) {
                    proxy.close()
                    ui.execute { cameraFailed(session) }
                    return@setAnalyzer
                }
                task.addOnCompleteListener { proxy.close() }
                    .addOnFailureListener { cameraFailed(session) }
                    .addOnSuccessListener { faces ->
                        if (session != cameraSession || !resumed) return@addOnSuccessListener
                        connect.isEnabled = true
                        val now = SystemClock.uptimeMillis()
                        if (now - lastSendTime < 40L) return@addOnSuccessListener
                        lastSendTime = now
                        val x = if (faces.isEmpty()) 0f else (
                            faces[0].boundingBox.centerX().toFloat() /
                                orientedWidth.coerceAtLeast(1) * 500f
                            ).coerceIn(0f, 500f)
                        face.evaluateJavascript("window.onAndroidFace && window.onAndroidFace($x, ${faces.size})", null)
                    }
            }
            try {
                val provider = future.get()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, frames)
                cameraProvider = provider
                analysis = frames
            } catch (_: Exception) {
                frames.clearAnalyzer()
                cameraFailed(session)
            }
        }, ui)
    }

    private fun cameraFailed(session: Int) {
        if (session != cameraSession) return
        stopTracking()
        message("Front camera or detector unavailable. Reopen the app to retry.")
    }

    private fun stopTracking() {
        cameraSession++
        disconnect()
        connect.isEnabled = false
        analysis?.let {
            it.clearAnalyzer()
            cameraProvider?.unbind(it)
        }
        analysis = null
        cameraProvider = null
    }

    @SuppressLint("MissingPermission")
    private fun connectPaired() {
        val attempt = ++generation
        connecting = true
        connect.text = "Cancel"
        radio.execute {
            var candidate: BluetoothSocket? = null
            try {
                val adapter = getSystemService(BluetoothManager::class.java)?.adapter
                val device = adapter?.bondedDevices?.singleOrNull { it.name == "MARK-03" }
                    ?: error("Pair exactly one MARK-03")
                val link = device.createRfcommSocketToServiceRecord(serial)
                candidate = link
                pendingSocket = link
                if (attempt != generation) {
                    link.close()
                    return@execute
                }
                link.connect()
                runOnUiThread {
                    if (attempt == generation) {
                        connecting = false
                        pendingSocket = null
                        socket = link
                        connect.text = "Disable turns"
                    } else runCatching { link.close() }
                }
            } catch (_: Exception) {
                runCatching { candidate?.close() }
                runOnUiThread {
                    if (attempt == generation) {
                        disconnect()
                        message("Check Bluetooth and pair one MARK-03 in Android settings")
                    }
                }
            } finally {
                if (pendingSocket === candidate && attempt != generation) pendingSocket = null
            }
        }
    }

    inner class FaceBridge {
        @JavascriptInterface fun sendCommand(cmd: String) {
            if (cmd != "L1\n" && cmd != "R1\n") return
            val link = socket ?: return
            runOnUiThread {
                if (socket !== link || !resumed || !connect.isEnabled) return@runOnUiThread
                if (!writing.compareAndSet(false, true)) return@runOnUiThread
                radio.execute {
                    try {
                        if (socket === link) {
                            link.outputStream.write(cmd.toByteArray())
                            link.outputStream.flush()
                        }
                    } catch (_: Exception) {
                        runOnUiThread { if (socket === link) disconnect() }
                    } finally {
                        writing.set(false)
                    }
                }
            }
        }
    }

    private fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun disconnect() {
        generation++
        connecting = false
        val pending = pendingSocket
        pendingSocket = null
        val link = socket
        socket = null
        connect.text = "Enable turns"
        runCatching { pending?.close() }
        runCatching { link?.close() }
    }

    override fun onPause() {
        resumed = false
        stopTracking()
        super.onPause()
    }

    override fun onDestroy() {
        cameraExecutor.shutdown()
        detector.close()
        radio.shutdown()
        face.destroy()
        super.onDestroy()
    }
}
