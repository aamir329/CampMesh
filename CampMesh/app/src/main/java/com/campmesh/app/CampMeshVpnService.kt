package com.campmesh.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.File

/** Android VPN front-end; packet translation is provided by the Hev SOCKS5 tun2socks AAR. */
class CampMeshVpnService : VpnService() {
    companion object {
        const val ACTION_START = "com.campmesh.app.vpn.START"
        const val ACTION_STOP = "com.campmesh.app.vpn.STOP"
        private const val CHANNEL_ID = "campmesh-internet-share"
        private const val NOTIFICATION_ID = 8217
    }

    @Volatile private var tun: ParcelFileDescriptor? = null
    @Volatile private var nativeThread: Thread? = null
    @Volatile private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTunnel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> startTunnel()
            else -> return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startTunnel() {
        if (tun != null) return
        stopping = false
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())

        try {
            val builder = Builder()
                .setSession("CampMesh Internet Sharing")
                .setMtu(1280)
                .addAddress("10.88.0.2", 32)
                .addAddress("fd88::2", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("2606:4700:4700::1111")
                .setBlocking(true)

            // Exclude CampMesh's process so its local SOCKS listener and app-side
            // Nearby transport cannot recurse into the VPN. Test the client tunnel
            // with another app (for example Chrome), not CampMesh's own WebView.
            try { builder.addDisallowedApplication(packageName) } catch (_: Exception) { }
            // Nearby Connections may use Google Play services' UID for its radio
            // transport. Keep that transport outside the VPN to prevent a tunnel loop.
            try { builder.addDisallowedApplication("com.google.android.gms") } catch (_: Exception) { }
            tun = builder.establish() ?: throw IllegalStateException("Android did not establish the VPN interface")

            val config = File(cacheDir, "campmesh-hev-tun.yml")
            config.writeText(
                """tunnel:
  name: tun0
  mtu: 1280
  ipv4: 10.88.0.1
  ipv6: 'fd88::1'
  icmp: 'off'
socks5:
  address: 127.0.0.1
  port: ${InternetShareController.LOCAL_SOCKS_PORT}
  udp: 'udp'
misc:
  connect-timeout: 12000
  tcp-read-write-timeout: 300000
  udp-read-write-timeout: 30000
  log-level: warn
""".trimIndent()
            )
            val fd = tun!!.fd
            nativeThread = Thread({
                try {
                    val nativeClass = Class.forName("hev.htproxy.TProxyService")
                    val start = nativeClass.getMethod("TProxyStartService", String::class.java, Int::class.javaPrimitiveType!!)
                    val result = start.invoke(null, config.absolutePath, fd) as? Boolean ?: false
                    if (!result && !stopping) stopSelf()
                } catch (e: Exception) {
                    android.util.Log.e("CampMeshVPN", "Hev tunnel failed to start", e)
                    if (!stopping) stopSelf()
                }
            }, "campmesh-hev-tun2socks").also { it.start() }
        } catch (e: Exception) {
            android.util.Log.e("CampMeshVPN", "Could not start VPN", e)
            stopTunnel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun buildNotification(): Notification {
        val open = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder
            .setContentTitle("CampMesh internet tunnel")
            .setContentText("Routing this phone's internet through its selected CampMesh gateway")
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setOngoing(true)
            .setContentIntent(pending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "CampMesh internet sharing", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun stopTunnel() {
        stopping = true
        try {
            val nativeClass = Class.forName("hev.htproxy.TProxyService")
            nativeClass.getMethod("TProxyStopService").invoke(null)
        } catch (_: Exception) { }
        try { tun?.close() } catch (_: Exception) { }
        tun = null
        nativeThread = null
    }

    override fun onRevoke() {
        stopTunnel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }
}
