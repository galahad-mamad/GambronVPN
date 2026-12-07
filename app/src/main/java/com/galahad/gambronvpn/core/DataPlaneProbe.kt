
package com.galahad.gambronvpn.core

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

object DataPlaneProbe {

    const val DATA_PROBE_REQUIRED_SUCCESSES = 2
    const val DATA_PROBE_RESEND_MS = 700L
    const val IRONCLAD_TCPING_TIMEOUT_MS = 10_000L

    private val DNS_PROBE_DST = byteArrayOf(8, 8, 8, 8)
    private val IRONCLAD_DNS_DST = byteArrayOf(1, 1, 1, 1)
    private const val HTTP_PROBE_HOST = "www.gstatic.com"
    private const val HTTP_PROBE_PATH = "/generate_204"

    private val nextIpId = AtomicInteger(1000)


    fun buildDnsProbePacket(
        srcIpv4: ByteArray = byteArrayOf(172.toByte(), 16, 0, 2),
        dstIpv4: ByteArray = DNS_PROBE_DST,
        labels: List<String> = listOf("cloudflare", "com"),
        queryId: Int = Random.nextInt(1, 65535),
        srcPort: Int = Random.nextInt(20_000, 60_000)
    ): ByteArray {
        val dnsPayload = buildDnsQuery(labels, queryId)
        return buildIpv4UdpPacket(
            srcIp = srcIpv4,
            dstIp = dstIpv4,
            srcPort = srcPort,
            dstPort = 53,
            payload = dnsPayload
        )
    }

    fun parseIpv4Bytes(ipv4: String?): ByteArray {
        val clean = ipv4?.trim()?.substringBefore('/').orEmpty()
        val parsed = runCatching {
            val addr = InetAddress.getByName(clean)
            if (addr is Inet4Address) addr.address else null
        }.getOrNull()
        return parsed ?: byteArrayOf(172.toByte(), 16, 0, 2)
    }

    fun buildDnsQuery(labels: List<String>, queryId: Int = Random.nextInt(1, 65535)): ByteArray {
        val out = ByteArrayOutputStream(36)
        out.write((queryId ushr 8) and 0xFF)
        out.write(queryId and 0xFF)
        out.write(0x01); out.write(0x00)
        out.write(0x00); out.write(0x01)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        out.write(0x00); out.write(0x00)
        for (label in labels) {
            val bytes = label.toByteArray(StandardCharsets.US_ASCII)
            out.write(bytes.size and 0xFF)
            out.write(bytes)
        }
        out.write(0x00)
        out.write(0x00); out.write(0x01)
        out.write(0x00); out.write(0x01)
        return out.toByteArray()
    }

    fun buildIpv4UdpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 20 + udpLen
        val pkt = ByteArray(totalLen)
        pkt[0] = 0x45
        pkt[1] = 0x00
        pkt[2] = ((totalLen ushr 8) and 0xFF).toByte()
        pkt[3] = (totalLen and 0xFF).toByte()
        val ipId = nextIpId.incrementAndGet() and 0xFFFF
        pkt[4] = ((ipId ushr 8) and 0xFF).toByte()
        pkt[5] = (ipId and 0xFF).toByte()
        pkt[8] = 64
        pkt[9] = 17
        System.arraycopy(srcIp, 0, pkt, 12, 4)
        System.arraycopy(dstIp, 0, pkt, 16, 4)
        val ipCsum = IpPacketValidator.computeIpv4Checksum(pkt, 20)
        pkt[10] = ((ipCsum ushr 8) and 0xFF).toByte()
        pkt[11] = (ipCsum and 0xFF).toByte()

        pkt[20] = ((srcPort ushr 8) and 0xFF).toByte()
        pkt[21] = (srcPort and 0xFF).toByte()
        pkt[22] = ((dstPort ushr 8) and 0xFF).toByte()
        pkt[23] = (dstPort and 0xFF).toByte()
        pkt[24] = ((udpLen ushr 8) and 0xFF).toByte()
        pkt[25] = (udpLen and 0xFF).toByte()
        System.arraycopy(payload, 0, pkt, 28, payload.size)

        val udpCsum = transportChecksum(srcIp, dstIp, 17, pkt, 20, udpLen)
        pkt[26] = ((udpCsum ushr 8) and 0xFF).toByte()
        pkt[27] = (udpCsum and 0xFF).toByte()
        return pkt
    }

    fun buildIpv4TcpPacket(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        seqNum: Long,
        ackNum: Long,
        flags: Int,
        window: Int = 65535,
        payload: ByteArray = ByteArray(0)
    ): ByteArray {
        val tcpLen = 20 + payload.size
        val totalLen = 20 + tcpLen
        val pkt = ByteArray(totalLen)
        pkt[0] = 0x45
        pkt[2] = ((totalLen ushr 8) and 0xFF).toByte()
        pkt[3] = (totalLen and 0xFF).toByte()
        val ipId = nextIpId.incrementAndGet() and 0xFFFF
        pkt[4] = ((ipId ushr 8) and 0xFF).toByte()
        pkt[5] = (ipId and 0xFF).toByte()
        pkt[6] = 0x40
        pkt[8] = 64
        pkt[9] = 6
        System.arraycopy(srcIp, 0, pkt, 12, 4)
        System.arraycopy(dstIp, 0, pkt, 16, 4)
        val ipCsum = IpPacketValidator.computeIpv4Checksum(pkt, 20)
        pkt[10] = ((ipCsum ushr 8) and 0xFF).toByte()
        pkt[11] = (ipCsum and 0xFF).toByte()

        pkt[20] = ((srcPort ushr 8) and 0xFF).toByte()
        pkt[21] = (srcPort and 0xFF).toByte()
        pkt[22] = ((dstPort ushr 8) and 0xFF).toByte()
        pkt[23] = (dstPort and 0xFF).toByte()
        writeU32(pkt, 24, seqNum)
        writeU32(pkt, 28, ackNum)
        pkt[32] = 0x50
        pkt[33] = (flags and 0x3F).toByte()
        pkt[34] = ((window ushr 8) and 0xFF).toByte()
        pkt[35] = (window and 0xFF).toByte()
        if (payload.isNotEmpty()) {
            System.arraycopy(payload, 0, pkt, 40, payload.size)
        }
        val tcpCsum = transportChecksum(srcIp, dstIp, 6, pkt, 20, tcpLen)
        pkt[36] = ((tcpCsum ushr 8) and 0xFF).toByte()
        pkt[37] = (tcpCsum and 0xFF).toByte()
        return pkt
    }


    fun extractDnsARecord(ipPacket: ByteArray, expectedPort: Int, expectedTxId: Int): ByteArray? {
        if (ipPacket.size < 20) return null
        val version = (ipPacket[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null
        val ihl = (ipPacket[0].toInt() and 0x0F) * 4
        if (ihl < 20 || ipPacket[9].toInt() != 17 || ipPacket.size < ihl + 8 + 12) return null
        val dstPort = ((ipPacket[ihl + 2].toInt() and 0xFF) shl 8) or (ipPacket[ihl + 3].toInt() and 0xFF)
        if (dstPort != expectedPort) return null

        val dnsOffset = ihl + 8
        val txId = ((ipPacket[dnsOffset].toInt() and 0xFF) shl 8) or (ipPacket[dnsOffset + 1].toInt() and 0xFF)
        if (txId != expectedTxId) return null

        val qdCount = ((ipPacket[dnsOffset + 4].toInt() and 0xFF) shl 8) or (ipPacket[dnsOffset + 5].toInt() and 0xFF)
        val anCount = ((ipPacket[dnsOffset + 6].toInt() and 0xFF) shl 8) or (ipPacket[dnsOffset + 7].toInt() and 0xFF)
        if (anCount <= 0) return null

        var pos = dnsOffset + 12
        repeat(qdCount) {
            pos = skipDnsName(ipPacket, pos) ?: return null
            pos += 4
            if (pos > ipPacket.size) return null
        }
        repeat(anCount) {
            pos = skipDnsName(ipPacket, pos) ?: return null
            if (pos + 10 > ipPacket.size) return null
            val rType = ((ipPacket[pos].toInt() and 0xFF) shl 8) or (ipPacket[pos + 1].toInt() and 0xFF)
            val rClass = ((ipPacket[pos + 2].toInt() and 0xFF) shl 8) or (ipPacket[pos + 3].toInt() and 0xFF)
            val rdLen = ((ipPacket[pos + 8].toInt() and 0xFF) shl 8) or (ipPacket[pos + 9].toInt() and 0xFF)
            pos += 10
            if (pos + rdLen > ipPacket.size) return null
            if (rType == 1 && rClass == 1 && rdLen == 4) {
                return ipPacket.copyOfRange(pos, pos + 4)
            }
            pos += rdLen
        }
        return null
    }


    suspend fun runIroncladHttp204Probe(
        localIpv4: ByteArray,
        sendPacket: (ByteArray) -> Unit,
        incomingPackets: Channel<ByteArray>,
        timeoutMs: Long = IRONCLAD_TCPING_TIMEOUT_MS
    ) {
        withTimeout(timeoutMs) {
            val dnsPort = Random.nextInt(20_000, 55_000)
            val dnsTxId = Random.nextInt(1, 65535)
            val dnsQueryPkt = buildDnsProbePacket(
                srcIpv4 = localIpv4,
                dstIpv4 = IRONCLAD_DNS_DST,
                labels = listOf("www", "gstatic", "com"),
                queryId = dnsTxId,
                srcPort = dnsPort
            )
            sendPacket(dnsQueryPkt)

            var resolvedIp: ByteArray? = null
            var lastDnsSend = System.currentTimeMillis()
            while (resolvedIp == null) {
                val pkt = withTimeout(800L) { incomingPackets.receiveCatching().getOrNull() }
                if (pkt != null) {
                    resolvedIp = extractDnsARecord(pkt, dnsPort, dnsTxId)
                }
                if (resolvedIp == null && System.currentTimeMillis() - lastDnsSend >= 700L) {
                    sendPacket(dnsQueryPkt)
                    lastDnsSend = System.currentTimeMillis()
                }
            }


            val tcpSport = Random.nextInt(20_000, 55_000)
            val tcpDport = 80
            var clientSeq = Random.nextLong(100_000L, 900_000_000L)
            var serverAck = 0L

            val synPkt = buildIpv4TcpPacket(
                srcIp = localIpv4,
                dstIp = resolvedIp,
                srcPort = tcpSport,
                dstPort = tcpDport,
                seqNum = clientSeq,
                ackNum = 0L,
                flags = TCP_SYN
            )
            sendPacket(synPkt)

            var synAcked = false
            while (!synAcked) {
                val pkt = incomingPackets.receive()
                val tcp = parseTcpSegment(pkt, tcpSport, tcpDport) ?: continue
                if ((tcp.flags and (TCP_SYN or TCP_ACK)) == (TCP_SYN or TCP_ACK)) {
                    clientSeq += 1L
                    serverAck = tcp.seq + 1L
                    synAcked = true
                } else if ((tcp.flags and TCP_RST) != 0) {
                    throw IOException("Ironclad TCP RST during SYN")
                }
            }

            val ackSyn = buildIpv4TcpPacket(
                srcIp = localIpv4,
                dstIp = resolvedIp,
                srcPort = tcpSport,
                dstPort = tcpDport,
                seqNum = clientSeq,
                ackNum = serverAck,
                flags = TCP_ACK
            )
            sendPacket(ackSyn)

            val httpReq = (
                "GET $HTTP_PROBE_PATH HTTP/1.1\r\n" +
                    "Host: $HTTP_PROBE_HOST\r\n" +
                    "Connection: close\r\n" +
                    "User-Agent: gambron-probe\r\n\r\n"
                ).toByteArray(StandardCharsets.US_ASCII)

            val dataPkt = buildIpv4TcpPacket(
                srcIp = localIpv4,
                dstIp = resolvedIp,
                srcPort = tcpSport,
                dstPort = tcpDport,
                seqNum = clientSeq,
                ackNum = serverAck,
                flags = TCP_ACK or TCP_PSH,
                payload = httpReq
            )
            clientSeq += httpReq.size
            sendPacket(dataPkt)

            val responseBuf = ByteArrayOutputStream()
            while (true) {
                val pkt = incomingPackets.receive()
                val tcp = parseTcpSegment(pkt, tcpSport, tcpDport) ?: continue
                if ((tcp.flags and TCP_RST) != 0) {
                    if (responseBuf.size() > 0) break
                    throw IOException("Ironclad TCP RST waiting for HTTP response")
                }
                if (tcp.payload.isNotEmpty() && tcp.seq == serverAck) {
                    responseBuf.write(tcp.payload)
                    serverAck += tcp.payload.size
                    sendPacket(
                        buildIpv4TcpPacket(
                            srcIp = localIpv4,
                            dstIp = resolvedIp,
                            srcPort = tcpSport,
                            dstPort = tcpDport,
                            seqNum = clientSeq,
                            ackNum = serverAck,
                            flags = TCP_ACK
                        )
                    )
                    val text = responseBuf.toString(StandardCharsets.US_ASCII.name())
                    if ("\r\n" in text || text.length >= 128) {
                        val statusLine = text.lineSequence().firstOrNull()?.trim().orEmpty()
                        val code = parseHttpStatusCode(statusLine)
                        if (code == 204) {
                            sendPacket(
                                buildIpv4TcpPacket(
                                    srcIp = localIpv4,
                                    dstIp = resolvedIp,
                                    srcPort = tcpSport,
                                    dstPort = tcpDport,
                                    seqNum = clientSeq,
                                    ackNum = serverAck,
                                    flags = TCP_FIN or TCP_ACK
                                )
                            )
                            return@withTimeout
                        } else if (code != null) {
                            throw IOException("Unexpected ironclad HTTP response: $statusLine")
                        }
                    }
                }
                if ((tcp.flags and TCP_FIN) != 0) {
                    break
                }
            }
            val finalStatus = responseBuf.toString(StandardCharsets.US_ASCII.name())
                .lineSequence().firstOrNull()?.trim().orEmpty()
            if (parseHttpStatusCode(finalStatus) != 204) {
                throw IOException("Unexpected ironclad HTTP response: $finalStatus")
            }
        }
    }

    internal fun parseHttpStatusCode(statusLine: String): Int? {
        val parts = statusLine.split(' ')
        if (parts.size < 2 || !parts[0].startsWith("HTTP/")) return null
        return parts[1].toIntOrNull()
    }

    private data class TcpSegment(
        val seq: Long,
        val ack: Long,
        val flags: Int,
        val payload: ByteArray
    )

    private fun parseTcpSegment(ipPacket: ByteArray, expectDstPort: Int, expectSrcPort: Int): TcpSegment? {
        if (ipPacket.size < 40) return null
        val version = (ipPacket[0].toInt() ushr 4) and 0x0F
        if (version != 4 || ipPacket[9].toInt() != 6) return null
        val ihl = (ipPacket[0].toInt() and 0x0F) * 4
        if (ihl < 20 || ipPacket.size < ihl + 20) return null
        val srcPort = ((ipPacket[ihl].toInt() and 0xFF) shl 8) or (ipPacket[ihl + 1].toInt() and 0xFF)
        val dstPort = ((ipPacket[ihl + 2].toInt() and 0xFF) shl 8) or (ipPacket[ihl + 3].toInt() and 0xFF)
        if (srcPort != expectSrcPort || dstPort != expectDstPort) return null

        val dataOffset = ((ipPacket[ihl + 12].toInt() ushr 4) and 0x0F) * 4
        if (dataOffset < 20 || ihl + dataOffset > ipPacket.size) return null
        val seq = readU32(ipPacket, ihl + 4)
        val ack = readU32(ipPacket, ihl + 8)
        val flags = ipPacket[ihl + 13].toInt() and 0x3F
        val totalLen = ((ipPacket[2].toInt() and 0xFF) shl 8) or (ipPacket[3].toInt() and 0xFF)
        val end = minOf(ipPacket.size, totalLen)
        val payload = if (ihl + dataOffset < end) {
            ipPacket.copyOfRange(ihl + dataOffset, end)
        } else {
            ByteArray(0)
        }
        return TcpSegment(seq, ack, flags, payload)
    }

    private fun skipDnsName(pkt: ByteArray, start: Int): Int? {
        var pos = start
        var steps = 0
        while (pos < pkt.size && steps++ < 128) {
            val len = pkt[pos].toInt() and 0xFF
            if (len == 0) return pos + 1
            if ((len and 0xC0) == 0xC0) return pos + 2
            pos += 1 + len
        }
        return null
    }

    private fun transportChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        proto: Int,
        segment: ByteArray,
        offset: Int,
        length: Int
    ): Int {
        var sum = 0L
        sum += ((srcIp[0].toInt() and 0xFF) shl 8) or (srcIp[1].toInt() and 0xFF)
        sum += ((srcIp[2].toInt() and 0xFF) shl 8) or (srcIp[3].toInt() and 0xFF)
        sum += ((dstIp[0].toInt() and 0xFF) shl 8) or (dstIp[1].toInt() and 0xFF)
        sum += ((dstIp[2].toInt() and 0xFF) shl 8) or (dstIp[3].toInt() and 0xFF)
        sum += proto.toLong()
        sum += length.toLong()

        var i = 0
        while (i + 1 < length) {
            val word = ((segment[offset + i].toInt() and 0xFF) shl 8) or
                (segment[offset + i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < length) {
            sum += ((segment[offset + i].toInt() and 0xFF) shl 8)
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFFL) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFFL).toInt()
    }

    private fun writeU32(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }

    private fun readU32(buf: ByteArray, offset: Int): Long =
        ((buf[offset].toLong() and 0xFFL) shl 24) or
            ((buf[offset + 1].toLong() and 0xFFL) shl 16) or
            ((buf[offset + 2].toLong() and 0xFFL) shl 8) or
            (buf[offset + 3].toLong() and 0xFFL)

    private const val TCP_FIN = 0x01
    private const val TCP_SYN = 0x02
    private const val TCP_RST = 0x04
    private const val TCP_PSH = 0x08
    private const val TCP_ACK = 0x10
}
