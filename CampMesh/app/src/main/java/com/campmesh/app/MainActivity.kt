package com.campmesh.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewClientCompat
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import android.provider.Settings
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject

class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var chatView: LinearLayout
    private lateinit var shareView: LinearLayout
    private lateinit var chatLog: TextView
    private lateinit var chatStatus: TextView
    private lateinit var chatInput: EditText
    private lateinit var ssidInput: EditText
    private lateinit var passInput: EditText
    private lateinit var peerSpinner: Spinner
    private var nearbyPeers: List<NearbyPeer> = emptyList()
    private lateinit var voiceBridge: VoiceCommandBridge
    private lateinit var usageText: TextView
    private lateinit var qrImage: ImageView
    private lateinit var shareButton: Button
    private lateinit var gatewayPeerSpinner: Spinner
    private lateinit var gatewaySourceSpinner: Spinner
    private lateinit var internetStatus: TextView
    private lateinit var mesh: MeshChat
    private var internetShare: InternetShareController? = null
    private var pendingVpnGateway = ""
    private var discoveredGateways: List<String> = emptyList()
    private var walkie: WalkieTalk? = null

    private var sharing = false
    private var meshStarted = false

    private val requestCode = 101
    private val vpnRequestCode = 202

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val content = FrameLayout(this)

        web = buildWeb()
        voiceBridge = VoiceCommandBridge(this)
        installSecureWebBridge(web)
        chatView = buildChat()
        shareView = buildShare()
        content.addView(web, match())
        content.addView(chatView, match())
        content.addView(shareView, match())

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#050505"))
        }
        bar.addView(navButton("Tools") { show(web) }, weightParams())
        bar.addView(navButton("Chat") { show(chatView) }, weightParams())
        bar.addView(navButton("Wi-Fi QR") { show(shareView) }, weightParams())

        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)

        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        show(web)
        requestNeededPermissions()
    }

    private fun match() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    private fun weightParams() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

    private fun navButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor("#111111"))
        setOnClickListener { action() }
    }

    private fun show(target: View) {
        listOf(web, chatView, shareView).forEach { it.visibility = if (it === target) View.VISIBLE else View.GONE }
    }


    @Suppress("SetJavaScriptEnabled")
    private fun buildWeb(): WebView {
        val v = WebView(this)
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        v.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        v.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                assetLoader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val isBundledApp = uri.scheme == "https" &&
                    uri.host == "appassets.androidplatform.net" &&
                    uri.path?.startsWith("/assets/") == true
                if (isBundledApp) return false
                if (uri.scheme == "https" || uri.scheme == "http" || uri.scheme == "sms" || uri.scheme == "tel") {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                }
                return true
            }
        }
        v.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String, callback: GeolocationPermissions.Callback
            ) {
                val trusted = origin == "https://appassets.androidplatform.net"
                callback.invoke(origin, trusted, false)
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val trusted = request.origin.toString() == "https://appassets.androidplatform.net"
                val allowed = if (trusted) request.resources.filter {
                    it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                }.toTypedArray() else emptyArray()
                if (allowed.isNotEmpty()) request.grant(allowed) else request.deny()
            }
        }
        return v
    }

    private fun installSecureWebBridge(target: WebView) {
        WebViewCompat.addWebMessageListener(
            target,
            "CampMeshNative",
            setOf("https://appassets.androidplatform.net")
        ) { _, message, sourceOrigin, isMainFrame, _ ->
            if (!isMainFrame || sourceOrigin.toString() != "https://appassets.androidplatform.net") return@addWebMessageListener
            runOnUiThread {
                when (message.data) {
                    "openNativeChat" -> show(chatView)
                    "openWifiQr" -> show(shareView)
                    "startVoiceCommand" -> voiceBridge.startVoiceCommand()
                }
            }
        }
    }

    private fun buildChat(): LinearLayout {
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.BLACK)
        }
        chatStatus = TextView(this).apply { setTextColor(Color.LTGRAY); text = "Starting..." }
        chatLog = TextView(this).apply { setTextColor(Color.WHITE); textSize = 16f }
        val scroll = ScrollView(this).apply { addView(chatLog) }
        chatInput = EditText(this).apply {
            hint = "Message"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        val send = Button(this).apply {
            text = "Send to group"
            setOnClickListener {
                val t = chatInput.text.toString().trim()
                if (t.isNotEmpty() && ::mesh.isInitialized) {
                    mesh.send(t)
                    chatLog.append("\nMe (group): $t")
                    chatInput.setText("")
                }
            }
        }
        peerSpinner = Spinner(this)
        peerSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("No nearby campers yet"))
        val privateSend = Button(this).apply {
            text = "Send privately"
            setOnClickListener {
                val t = chatInput.text.toString().trim()
                val selected = nearbyPeers.getOrNull(peerSpinner.selectedItemPosition)
                if (t.isNotEmpty() && selected != null && ::mesh.isInitialized) {
                    mesh.sendPrivate(selected.endpointId, t)
                    chatLog.append("\nMe → ${selected.name} (private): $t")
                    chatInput.setText("")
                } else {
                    Toast.makeText(this@MainActivity, "Connect to a nearby camper and select them first", Toast.LENGTH_SHORT).show()
                }
            }
        }
        l.addView(chatStatus)
        val talk = Button(this).apply {
            text = "Hold to talk (works with no internet)"
            setOnTouchListener { _, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { walkie?.startTalking(); true }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { walkie?.stopTalking(); true }
                    else -> false
                }
            }
        }
        l.addView(talk)
        l.addView(peerSpinner)
        l.addView(privateSend)
        l.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(chatInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(send)
        l.addView(row)
        return l
    }

    private fun buildShare(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val l = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.BLACK)
        }
        val heading = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 20f
            text = "Internet Sharing"
        }
        val info = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            text = "Choose either Android Hotspot mode (the phone shares data using Android's built-in tethering) or CampMesh VPN Gateway mode (the SIM phone stays without a hotspot and forwards internet through nearby CampMesh connections). Keep the gateway phone awake while sharing."
        }
        val hotspotSettings = Button(this).apply {
            text = "Open Android Hotspot Settings"
            setOnClickListener {
                try {
                    startActivity(Intent("android.settings.TETHER_SETTINGS"))
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                }
            }
        }
        ssidInput = EditText(this).apply { hint = "Hotspot name (SSID)"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        passInput = EditText(this).apply { hint = "Hotspot password"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        shareButton = Button(this).apply {
            text = "Generate Hotspot QR"
            setOnClickListener { if (sharing) stopSharing() else startSharing() }
        }
        qrImage = ImageView(this)
        usageText = TextView(this).apply { setTextColor(Color.WHITE) }

        val divider = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 18f
            text = "CampMesh VPN Gateway (Hotspot OFF)"
        }
        val gatewayInfo = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            text = "Gateway phone: choose whether to share an existing Wi-Fi internet connection or SIM mobile data, then tap Start Gateway. Normal hotspot is not required for the CampMesh phone-to-phone VPN route. Keep CampMesh open and the phone awake. Client phone: select the gateway and tap Connect with VPN; Android will ask permission and the gateway owner must approve access. Data charges depend on the selected source."
        }
        gatewaySourceSpinner = Spinner(this)
        gatewaySourceSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("SIM mobile data", "Existing Wi-Fi"))
        gatewayPeerSpinner = Spinner(this)
        gatewayPeerSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("No gateway announced yet"))
        val startGateway = Button(this).apply {
            text = "Start SIM Internet Gateway"
            setOnClickListener {
                val controller = internetShare
                if (controller == null) Toast.makeText(this@MainActivity, "Nearby CampMesh is still starting. Wait a moment.", Toast.LENGTH_SHORT).show()
                else {
                    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    controller.startGateway(if (gatewaySourceSpinner.selectedItemPosition == 1) "wifi" else "cellular")
                }
            }
        }
        val connectGateway = Button(this).apply {
            text = "Connect to Selected Gateway (VPN)"
            setOnClickListener {
                val gatewayName = discoveredGateways.getOrNull(gatewayPeerSpinner.selectedItemPosition)
                if (gatewayName.isNullOrBlank()) {
                    Toast.makeText(this@MainActivity, "No gateway announced yet. Start Gateway on the SIM phone and keep both CampMesh apps open.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                pendingVpnGateway = gatewayName
                val controller = internetShare
                if (controller == null) {
                    Toast.makeText(this@MainActivity, "Nearby CampMesh is not ready yet.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                stopService(Intent(this@MainActivity, CampMeshVpnService::class.java).setAction(CampMeshVpnService.ACTION_STOP))
                controller.startClient(gatewayName)
                val prepare = VpnService.prepare(this@MainActivity)
                if (prepare != null) startActivityForResult(prepare, vpnRequestCode) else startVpnTunnel()
            }
        }
        val stopInternet = Button(this).apply {
            text = "Stop VPN / Gateway"
            setOnClickListener {
                internetShare?.stopClient()
                internetShare?.stopGateway()
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                stopService(Intent(this@MainActivity, CampMeshVpnService::class.java).setAction(CampMeshVpnService.ACTION_STOP))
                pendingVpnGateway = ""
            }
        }
        internetStatus = TextView(this).apply {
            setTextColor(Color.WHITE)
            text = "Internet sharing is stopped."
        }

        l.addView(heading)
        l.addView(info)
        l.addView(hotspotSettings)
        l.addView(ssidInput)
        l.addView(passInput)
        l.addView(shareButton)
        l.addView(qrImage, LinearLayout.LayoutParams(480, 480))
        l.addView(usageText)
        l.addView(divider)
        l.addView(gatewayInfo)
        l.addView(gatewaySourceSpinner)
        l.addView(gatewayPeerSpinner)
        l.addView(startGateway)
        l.addView(connectGateway)
        l.addView(stopInternet)
        l.addView(internetStatus)
        scroll.addView(l)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return root
    }

    private fun startVpnTunnel() {
        if (pendingVpnGateway.isBlank()) return
        val intent = Intent(this, CampMeshVpnService::class.java).setAction(CampMeshVpnService.ACTION_START)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        internetStatus.text = "VPN requested. Waiting for the gateway ${pendingVpnGateway}…"
    }

    @Deprecated("Android VPN consent callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == vpnRequestCode) {
            if (resultCode == Activity.RESULT_OK) startVpnTunnel()
            else {
                internetShare?.stopClient()
                pendingVpnGateway = ""
                internetStatus.text = "VPN permission was not granted."
            }
        }
    }

    private fun startSharing() {
        val ssid = ssidInput.text.toString().trim()
        val pass = passInput.text.toString()
        if (ssid.isEmpty()) {
            Toast.makeText(this, "Enter the hotspot name first", Toast.LENGTH_SHORT).show()
            return
        }
        sharing = true
        shareButton.text = "Clear QR code"
        val wifiQr = if (pass.isEmpty()) "WIFI:T:nopass;S:$ssid;;" else "WIFI:T:WPA;S:$ssid;P:$pass;;"
        qrImage.setImageBitmap(makeQr(wifiQr))
        usageText.text = "QR generated. Enable the hotspot in Android settings first. Android will then share this phone's mobile data with devices that join this Wi-Fi network. This is the easiest, fastest sharing mode."
    }

    private fun stopSharing() {
        sharing = false
        qrImage.setImageDrawable(null)
        shareButton.text = "Generate Wi-Fi QR"
        usageText.text = "QR cleared."
    }

    private fun makeQr(text: String): Bitmap {
        val size = 512
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) for (y in 0 until size) {
            bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
        }
        return bmp
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= 31) {
            needed += listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        }
        if (Build.VERSION.SDK_INT >= 33) {
            needed += "android.permission.NEARBY_WIFI_DEVICES"
        }
        val missing = needed.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) startMesh() else requestPermissions(missing.toTypedArray(), requestCode)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == this.requestCode) {
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                startMesh()
            } else {
                chatStatus.text = "Nearby chat needs the requested microphone, location and nearby-device permissions. Enable them in App settings, then reopen CampMesh."
            }
        }
    }

    private fun startMesh() {
        if (meshStarted) return
        meshStarted = true
        val name = "Camper" + (100..999).random()
        mesh = MeshChat(
            context = this,
            displayName = name,
            onMessage = { msg -> runOnUiThread { chatLog.append("\n$msg") } },
            onStatus = { s -> runOnUiThread { chatStatus.text = s } },
            onPeersChanged = { peers -> runOnUiThread {
                nearbyPeers = peers
                val labels = if (peers.isEmpty()) listOf("No nearby campers yet") else peers.map { it.name }
                peerSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            } }
        )
        internetShare = InternetShareController(this, mesh, { status ->
            runOnUiThread {
                if (::internetStatus.isInitialized) internetStatus.text = status
                if (::usageText.isInitialized && status.contains("Gateway", ignoreCase = true)) usageText.text = status
                if (status == "Internet Gateway stopped.") {
                    window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                if (status.contains("VPN route has been disconnected", ignoreCase = true)) {
                    pendingVpnGateway = ""
                    stopService(Intent(this@MainActivity, CampMeshVpnService::class.java).setAction(CampMeshVpnService.ACTION_STOP))
                }
            }
        }, { gateways ->
            runOnUiThread {
                discoveredGateways = gateways
                val labels = if (gateways.isEmpty()) listOf("No gateway announced yet") else gateways
                if (::gatewayPeerSpinner.isInitialized) {
                    gatewayPeerSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
                }
            }
        }, { peerName, decision ->
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    decision(false)
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Share mobile data?")
                        .setMessage("$peerName is requesting internet access through this phone's SIM. Allow this device to use your mobile data?")
                        .setPositiveButton("Allow") { _, _ -> decision(true) }
                        .setNegativeButton("Deny") { _, _ -> decision(false) }
                        .setOnCancelListener { decision(false) }
                        .show()
                }
            }
        })
        walkie = WalkieTalk(mesh).also { w -> mesh.onAudio = { w.playIncoming(it) } }
        try {
            mesh.start()
        } catch (e: Exception) {
            chatStatus.text = "Chat could not start: ${e.message}"
        }
    }

    override fun onDestroy() {
        walkie?.close()
        internetShare?.close()
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        stopService(Intent(this, CampMeshVpnService::class.java).setAction(CampMeshVpnService.ACTION_STOP))
        if (meshStarted) mesh.stop()
        voiceBridge.destroy()
        super.onDestroy()
    }

    /** Offline, on-device speech recognition for local CampMesh navigation commands. */
    inner class VoiceCommandBridge(private val activity: Activity) {
        private var recognizer: SpeechRecognizer? = null

        fun startVoiceCommand() {
            runOnUiThread {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    report("Microphone permission is required for voice commands.", false)
                    return@runOnUiThread
                }
                if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)) {
                    report("This phone does not currently provide offline speech recognition. Install an offline speech/language pack or use the navigation buttons.", false)
                    return@runOnUiThread
                }
                try {
                    recognizer?.destroy()
                    recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity)
                    recognizer?.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) { report("Listening offline…", false) }
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() { report("Processing on this phone…", false) }
                        override fun onError(error: Int) {
                            report("Offline voice recognition stopped (code $error). Try again or use the buttons.", false)
                        }
                        override fun onResults(results: Bundle?) {
                            val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            if (words.isNullOrBlank()) report("I did not catch that. Please try again.", false)
                            else report(words, true)
                        }
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    }
                    recognizer?.startListening(intent)
                } catch (e: Exception) {
                    report("Could not start offline voice recognition: ${e.message ?: "unavailable"}", false)
                }
            }
        }

        private fun report(message: String, isResult: Boolean) {
            val quoted = JSONObject.quote(message)
            val callback = if (isResult) "onResult" else "onStatus"
            runOnUiThread {
                web.evaluateJavascript("window.CampMeshVoice && window.CampMeshVoice.$callback($quoted)", null)
            }
        }

        fun destroy() {
            try { recognizer?.cancel(); recognizer?.destroy() } catch (_: Exception) { }
            recognizer = null
        }
    }

    @Deprecated("Handles back navigation for this simple app")
    override fun onBackPressed() {
        if (web.visibility != View.VISIBLE) {
            show(web)
        } else if (web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
