package com.anon.privacy.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.anon.privacy.MainActivity
import com.anon.privacy.R
import com.anon.privacy.firewall.DnsPackets
import com.anon.privacy.firewall.FilterListStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import javax.inject.Inject

/**
 * Local DNS firewall.
 *
 * The VPN only routes the fake DNS resolver address, so ordinary app traffic
 * continues to flow normally while every DNS lookup is inspected here. Blocked
 * hosts receive an NXDOMAIN answer; allowed hosts are forwarded to public DNS
 * resolvers. No DNS payload is transmitted anywhere except to those resolvers.
 */
@AndroidEntryPoint
class DnsFirewallService : VpnService() {

    @Inject lateinit var filterLists: FilterListStore
    @Inject lateinit var controller: FirewallController

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelJob: Job? = null
    private var descriptor: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                controller.onServiceStopped()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (VpnService.prepare(this) != null) {
                    // Satisfy the startForegroundService contract before stopping.
                    startForegroundNotification()
                    controller.onServiceError("Android VPN permission is required")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        startForegroundNotification()

        if (tunnelJob?.isActive != true) {
            tunnelJob = serviceScope.launch { runTunnel() }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        controller.onServiceError("Android revoked VPN access")
        serviceScope.launch {
            stopTunnel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        controller.onServiceStopped()
        serviceScope.cancel()
        closeTunnel()
        super.onDestroy()
    }

    private suspend fun runTunnel() {
        val tun = try {
            filterLists.ensureLoaded()
            buildTunnel()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            controller.onServiceError(e.message ?: "Could not load the filter lists")
            null
        }

        if (tun == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        descriptor = tun
        controller.onServiceStarted()
        val input = FileInputStream(tun.fileDescriptor)
        val output = FileOutputStream(tun.fileDescriptor)

        try {
            val buffer = ByteArray(32_768)
            while (serviceScope.isActive) {
                val read = withContext(Dispatchers.IO) {
                    try {
                        input.read(buffer)
                    } catch (_: IOException) {
                        -1
                    }
                }
                if (read <= 0) break

                val packet = buffer.copyOf(read)
                val parsed = DnsPackets.parseUdp(packet) ?: continue
                if (parsed.dstPort != DnsPackets.PORT) continue

                val query = DnsPackets.parseQuery(parsed.payload) ?: continue
                val responsePayload = if (filterLists.isBlocked(query.name)) {
                    controller.recordBlocked(query.name)
                    DnsPackets.blockedResponse(query)
                } else {
                    val upstream = resolveWithUpstream(parsed.payload)
                    if (upstream != null) {
                        controller.recordAllowed()
                        upstream
                    } else {
                        DnsPackets.failureResponse(query)
                    }
                }

                val responsePacket = DnsPackets.buildUdp(
                    srcIp = parsed.dstIp,
                    srcPort = DnsPackets.PORT,
                    dstIp = parsed.srcIp,
                    dstPort = parsed.srcPort,
                    payload = responsePayload,
                )
                withContext(Dispatchers.IO) {
                    output.write(responsePacket)
                    output.flush()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (serviceScope.isActive) {
                controller.onServiceError(
                    e.message ?: "The firewall tunnel stopped unexpectedly"
                )
            }
        } finally {
            runCatching { input.close() }
            runCatching { output.close() }
            closeTunnel()
            if (serviceScope.isActive) {
                controller.onServiceStopped()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun buildTunnel(): ParcelFileDescriptor? {
        return try {
            val builder = Builder()
                .setSession("Anon Privacy Firewall")
                .setMtu(1500)
                .addAddress(VPN_ADDRESS, 32)
                .addDnsServer(VPN_ADDRESS)
                .addRoute(VPN_ADDRESS, 32)
                .setBlocking(true)

            builder.establish()
        } catch (e: Exception) {
            controller.onServiceError(e.message ?: "Could not establish the VPN tunnel")
            null
        }
    }

    /**
     * Forwards the original DNS wire payload to a public resolver. This avoids
     * host-name parsing and keeps the service limited to DNS interception,
     * which is the feature exposed as "Firewall" in the dashboard.
     */
    private suspend fun resolveWithUpstream(payload: ByteArray): ByteArray? =
        withContext(Dispatchers.IO) {
            if (payload.size < 2) return@withContext null

            // A fresh socket per lookup prevents a late answer to an earlier
            // query from being mistaken for this query's response.
            val socket = try {
                DatagramSocket().apply { soTimeout = 6_000 }
            } catch (_: Exception) {
                return@withContext null
            }
            runCatching { protect(socket) }
            try {
                for (server in UPSTREAM_SERVERS) {
                    try {
                        val request = DatagramPacket(
                            payload,
                            payload.size,
                            InetAddress.getByName(server),
                            DnsPackets.PORT,
                        )
                        val responseBuffer = ByteArray(65_536)
                        val response = DatagramPacket(responseBuffer, responseBuffer.size)
                        socket.send(request)
                        socket.receive(response)

                        val matchesQuery = response.length >= 2 &&
                            responseBuffer[0] == payload[0] &&
                            responseBuffer[1] == payload[1]
                        if (matchesQuery) {
                            return@withContext responseBuffer.copyOf(response.length)
                        }
                    } catch (_: Exception) {
                        // Try the next resolver.
                    }
                }
            } catch (_: Exception) {
                // Reported to the app as SERVFAIL when every resolver fails.
            } finally {
                runCatching { socket.close() }
            }
            null
        }

    private fun stopTunnel() {
        tunnelJob?.cancel()
        tunnelJob = null
        closeTunnel()
    }

    private fun closeTunnel() {
        runCatching { descriptor?.close() }
        descriptor = null
    }

    private fun startForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Anon Privacy firewall",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Shows while the local DNS firewall is filtering lookups"
                }
            )
        }

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopSelf = PendingIntent.getService(
            this,
            1,
            Intent(this, DnsFirewallService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_firewall)
            .setContentTitle("Anon Privacy firewall is active")
            .setContentText("Blocking tracker and advertising DNS lookups")
            .setContentIntent(openApp)
            .addAction(0, "Stop", stopSelf)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val ACTION_START = "com.anon.privacy.FIREWALL_START"
        const val ACTION_STOP = "com.anon.privacy.FIREWALL_STOP"

        private const val CHANNEL_ID = "firewall"
        private const val NOTIFICATION_ID = 4815
        private const val VPN_ADDRESS = "10.111.0.53"
        private val UPSTREAM_SERVERS = listOf("1.1.1.1", "8.8.8.8", "9.9.9.9")
    }
}
