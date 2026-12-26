package com.aegises.app.service.advanced

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.aegises.app.MainActivity
import com.aegises.app.R
import com.aegises.app.data.repository.AegisesRepository
import com.aegises.app.domain.model.BehaviourSignal
import com.aegises.app.domain.model.ReasonSeverity
import com.aegises.app.service.notification.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import javax.inject.Inject

/**
 * Local on-device DNS-only VPN service for Advanced Mode.
 *
 * Privacy & Safety Design:
 * - Routes ONLY local virtual DNS resolver (`10.215.173.2/32`) through the TUN interface so regular
 *   app traffic flows natively without breaking TLS, banking apps, or connectivity.
 * - Extracts ONLY queried domain names (UDP/53 DNS QNAME) locally on the phone — NO TLS decryption,
 *   NO MITM certificates, NO external VPN server.
 * - Forwards DNS packets cleanly to upstream `1.1.1.1:53` via `VpnService.protect(socket)` and writes
 *   the authentic response back into the TUN interface.
 */
@AndroidEntryPoint
class AegisesLocalVpnService : VpnService() {

    @Inject lateinit var repository: AegisesRepository
    @Inject lateinit var notificationHelper: NotificationHelper

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vpnInterface: ParcelFileDescriptor? = null
    @Volatile private var running = false

    companion object {
        const val ACTION_START = "com.aegises.app.vpn.START"
        const val ACTION_STOP = "com.aegises.app.vpn.STOP"
        private const val VPN_ADDRESS = "10.215.173.1"
        private const val VIRTUAL_DNS = "10.215.173.2"
        private const val UPSTREAM_DNS = "1.1.1.1"
        private const val NOTIFICATION_ID = 41001

        private val _isRunning = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunning.asStateFlow()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }
        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        if (running) return
        notificationHelper.ensureChannels()
        startForeground(NOTIFICATION_ID, buildForegroundNotification())

        val builder = Builder()
            .setSession("AEGISES Local Domain Monitor")
            .setMtu(1500)
            .addAddress(VPN_ADDRESS, 32)
            .addDnsServer(VIRTUAL_DNS)
            .addRoute(VIRTUAL_DNS, 32)
            .also { runCatching { it.addDisallowedApplication(packageName) } }

        val pfd = runCatching { builder.establish() }.getOrNull()
        if (pfd == null) {
            stopVpn()
            return
        }
        vpnInterface = pfd
        running = true
        _isRunning.value = true

        scope.launch {
            runPacketLoop(pfd)
        }
    }

    private fun runPacketLoop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val packet = ByteArray(32767)

        while (running) {
            val length = runCatching { input.read(packet) }.getOrDefault(-1)
            if (length <= 0) {
                if (!running) break
                continue
            }
            handleIpPacket(packet, length, output)
        }
    }

    private fun handleIpPacket(buf: ByteArray, len: Int, tunOut: FileOutputStream) {
        if (len < 28) return
        val version = (buf[0].toInt() ushr 4) and 0x0F
        if (version != 4) return
        val ihl = (buf[0].toInt() and 0x0F) * 4
        val protocol = buf[9].toInt() and 0xFF
        if (protocol != 17 || len < ihl + 8) return // UDP only for DNS route

        val srcPort = ((buf[ihl].toInt() and 0xFF) shl 8) or (buf[ihl + 1].toInt() and 0xFF)
        val dstPort = ((buf[ihl + 2].toInt() and 0xFF) shl 8) or (buf[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val dnsOffset = ihl + 8
        val dnsLen = len - dnsOffset
        if (dnsLen <= 0) return

        val domain = DnsAndSniParser.extractDnsQueryDomain(buf, dnsOffset, dnsLen)
        if (domain != null) {
            val (suspicious, reason) = DnsAndSniParser.evaluateDomain(domain)
            scope.launch {
                repository.recordContactedDomain(domain, "DNS", suspicious, reason)
                if (suspicious) {
                    repository.recordBehaviourSignals(
                        listOf(
                            BehaviourSignal(
                                packageName = null,
                                appName = "Device Network (Local VPN)",
                                signalType = "CONTACTED_DOMAIN",
                                summary = "Suspicious domain lookup: $domain",
                                evidence = reason ?: "Flagged by local DNS metadata check (suspicious evidence, not proof).",
                                severity = ReasonSeverity.WARNING,
                                detectedAtMs = System.currentTimeMillis(),
                                source = "LOCAL_VPN",
                            ),
                        ),
                    )
                }
            }
        }

        // Forward DNS query upstream via protected UDP socket so device DNS continues working seamlessly
        val queryCopy = buf.copyOfRange(dnsOffset, dnsOffset + dnsLen)
        val srcIp = buf.copyOfRange(12, 16)
        val dstIp = buf.copyOfRange(16, 20)

        scope.launch {
            forwardDnsAndWriteReply(queryCopy, srcIp, dstIp, srcPort, dstPort, tunOut)
        }
    }

    private fun forwardDnsAndWriteReply(
        dnsQuery: ByteArray,
        clientIp: ByteArray,
        serverIp: ByteArray,
        clientPort: Int,
        serverPort: Int,
        tunOut: FileOutputStream,
    ) {
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket()
            protect(socket)
            socket.soTimeout = 3000
            val upstream = InetAddress.getByName(UPSTREAM_DNS)
            socket.send(DatagramPacket(dnsQuery, dnsQuery.size, upstream, 53))

            val respBuf = ByteArray(2048)
            val respPacket = DatagramPacket(respBuf, respBuf.size)
            socket.receive(respPacket)
            val dnsResp = respBuf.copyOf(respPacket.length)

            val ipUdpReply = buildIpv4UdpPacket(
                srcIp = serverIp,
                dstIp = clientIp,
                srcPort = serverPort,
                dstPort = clientPort,
                payload = dnsResp,
            )
            synchronized(tunOut) {
                tunOut.write(ipUdpReply)
            }
        } catch (_: Exception) {
            // Upstream timeout / offline: ignore gracefully
        } finally {
            socket?.close()
        }
    }

    private fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray,
    ): ByteArray {
        val totalLen = 20 + 8 + payload.size
        val out = ByteArray(totalLen)
        val bb = ByteBuffer.wrap(out)

        // IPv4 Header
        bb.put(0x45.toByte())
        bb.put(0x00.toByte())
        bb.putShort(totalLen.toShort())
        bb.putShort(0) // ID
        bb.putShort(0x4000.toShort()) // DF
        bb.put(64.toByte()) // TTL
        bb.put(17.toByte()) // UDP
        bb.putShort(0) // checksum placeholder
        bb.put(srcIp)
        bb.put(dstIp)

        // IPv4 Header Checksum
        val ipChecksum = ipv4Checksum(out, 0, 20)
        out[10] = (ipChecksum ushr 8).toByte()
        out[11] = (ipChecksum and 0xFF).toByte()

        // UDP Header
        val udpLen = 8 + payload.size
        bb.putShort(srcPort.toShort())
        bb.putShort(dstPort.toShort())
        bb.putShort(udpLen.toShort())
        bb.putShort(0) // UDP checksum optional in IPv4
        bb.put(payload)
        return out
    }

    private fun ipv4Checksum(buf: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + length) {
            val word = ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun buildForegroundNotification(): Notification {
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_ADVANCED_VPN)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("AEGISES Local Domain Monitor")
            .setContentText("Monitoring DNS lookups on-device. No traffic is decrypted or uploaded.")
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun stopVpn() {
        running = false
        _isRunning.value = false
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        scope.cancel()
        super.onDestroy()
    }
}
