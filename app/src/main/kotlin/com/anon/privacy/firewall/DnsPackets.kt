package com.anon.privacy.firewall

import java.util.Locale

/**
 * Minimal IPv4/UDP/DNS codec used by the firewall tunnel.
 *
 * Only plain DNS queries (UDP/53) are handled: the VPN routes just the fake DNS
 * server address, so every packet arriving on the tunnel is a DNS lookup from
 * an app on the device.
 */
internal object DnsPackets {

    const val PORT = 53

    data class UdpPacket(
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val payload: ByteArray,
    )

    data class DnsQuery(
        val id: Int,
        val name: String,
        val type: Int,
        val question: ByteArray,
    )

    fun parseUdp(packet: ByteArray): UdpPacket? {
        if (packet.size < 28) return null
        // Version 4, header length in 32-bit words.
        if ((packet[0].toInt() and 0xF0) != 0x40) return null
        val headerLength = (packet[0].toInt() and 0x0F) * 4
        if (headerLength < 20 || packet.size < headerLength + 8) return null
        if (packet[9].toInt() != 17) return null // UDP
        if ((packet[6].toInt() and 0x3F) != 0) return null // fragment

        val totalLength = u16(packet, 2)
        if (totalLength < headerLength + 8) return null
        val end = minOf(totalLength, packet.size)

        val udpLength = u16(packet, headerLength + 4)
        if (udpLength < 8) return null

        val payloadStart = headerLength + 8
        val payloadEnd = minOf(payloadStart + (udpLength - 8), end)
        if (payloadEnd <= payloadStart) return null

        return UdpPacket(
            srcIp = packet.copyOfRange(12, 16),
            dstIp = packet.copyOfRange(16, 20),
            srcPort = u16(packet, headerLength),
            dstPort = u16(packet, headerLength + 2),
            payload = packet.copyOfRange(payloadStart, payloadEnd),
        )
    }

    fun parseQuery(payload: ByteArray): DnsQuery? {
        if (payload.size < 17) return null
        val id = u16(payload, 0)
        val flags = u16(payload, 2)
        if ((flags and 0x8000) != 0) return null // already a response
        if (u16(payload, 4) < 1) return null // QDCOUNT

        val name = StringBuilder()
        var pos = 12
        while (pos < payload.size) {
            val length = payload[pos].toInt() and 0xFF
            if (length == 0) {
                pos++
                break
            }
            if ((length and 0xC0) != 0) return null // compression pointer
            if (length > 63 || pos + 1 + length > payload.size) return null
            if (name.isNotEmpty()) name.append('.')
            name.append(String(payload, pos + 1, length, Charsets.US_ASCII))
            pos += 1 + length
        }
        if (pos + 4 > payload.size) return null

        val type = u16(payload, pos)
        val host = name.toString().lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty()) return null

        return DnsQuery(
            id = id,
            name = host,
            type = type,
            question = payload.copyOfRange(12, pos + 4),
        )
    }

    /** NXDOMAIN answer for a blocked lookup. */
    fun blockedResponse(query: DnsQuery): ByteArray = header(query.id, 0x8183) + query.question

    /** SERVFAIL answer, used when every upstream resolver failed. */
    fun failureResponse(query: DnsQuery): ByteArray = header(query.id, 0x8182) + query.question

    fun buildUdp(
        srcIp: ByteArray,
        srcPort: Int,
        dstIp: ByteArray,
        dstPort: Int,
        payload: ByteArray,
    ): ByteArray {
        val totalLength = 20 + 8 + payload.size
        val packet = ByteArray(totalLength)
        packet[0] = 0x45
        packet[2] = (totalLength shr 8).toByte()
        packet[3] = totalLength.toByte()
        packet[6] = 0x40 // don't fragment
        packet[8] = 64 // TTL
        packet[9] = 17 // UDP
        System.arraycopy(srcIp, 0, packet, 12, 4)
        System.arraycopy(dstIp, 0, packet, 16, 4)

        val checksum = ipv4Checksum(packet)
        packet[10] = (checksum shr 8).toByte()
        packet[11] = checksum.toByte()

        packet[20] = (srcPort shr 8).toByte()
        packet[21] = srcPort.toByte()
        packet[22] = (dstPort shr 8).toByte()
        packet[23] = dstPort.toByte()
        val udpLength = 8 + payload.size
        packet[24] = (udpLength shr 8).toByte()
        packet[25] = udpLength.toByte()
        // UDP checksum is optional for IPv4; zero means "not computed".

        System.arraycopy(payload, 0, packet, 28, payload.size)
        return packet
    }

    private fun header(id: Int, flags: Int): ByteArray {
        val bytes = ByteArray(12)
        bytes[0] = (id shr 8).toByte()
        bytes[1] = id.toByte()
        bytes[2] = (flags shr 8).toByte()
        bytes[3] = flags.toByte()
        bytes[5] = 1 // QDCOUNT
        return bytes
    }

    private fun ipv4Checksum(header: ByteArray): Int {
        var sum = 0
        var i = 0
        while (i < 20) {
            sum += ((header[i].toInt() and 0xFF) shl 8) or (header[i + 1].toInt() and 0xFF)
            i += 2
        }
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv() and 0xFFFF
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
}
