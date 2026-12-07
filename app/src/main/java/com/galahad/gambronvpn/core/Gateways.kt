
package com.galahad.gambronvpn.core

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Locale
import kotlin.random.Random

enum class IpScan(val type: String) {
    V4("v4"),
    V6("v6"),
    BOTH("both");

    val wantV4: Boolean get() = this == V4 || this == BOTH
    val wantV6: Boolean get() = this == V6 || this == BOTH

    val label: String
        get() = when (this) {
            V4 -> "ipv4"
            V6 -> "ipv6"
            BOTH -> "dual-stack"
        }

    companion object {
        fun parse(value: String?): IpScan = when (value?.trim()?.lowercase(Locale.ROOT)) {
            "6", "v6", "ipv6" -> V6
            "both", "all", "dual", "dual-stack" -> BOTH
            else -> V4
        }
    }
}

data class ScanStrategy(
    val concurrency: Int,
    val perProbeTimeoutMs: Long,
    val overallDeadlineMs: Long,
    val quietAfterFirstMs: Long,
    val targetSuccesses: Int,
    val earlyExitFirst: Boolean,
    val fullSubnet: Boolean,
    val samplePerCidr: Int
)

enum class ScanMode(val type: String) {
    TURBO("turbo"),
    BALANCED("balanced"),
    THOROUGH("thorough"),
    VERIFIED("verified"),
    IRONCLAD("ironclad");

    fun strategy(): ScanStrategy = when (this) {
        TURBO -> ScanStrategy(
            concurrency = 20,
            perProbeTimeoutMs = 6_000L,
            overallDeadlineMs = 45_000L,
            quietAfterFirstMs = 0L,
            targetSuccesses = 1,
            earlyExitFirst = true,
            fullSubnet = false,
            samplePerCidr = 64
        )
        BALANCED -> ScanStrategy(
            concurrency = 16,
            perProbeTimeoutMs = 6_000L,
            overallDeadlineMs = 120_000L,
            quietAfterFirstMs = 20_000L,
            targetSuccesses = 6,
            earlyExitFirst = false,
            fullSubnet = false,
            samplePerCidr = 140
        )
        THOROUGH -> ScanStrategy(
            concurrency = 20,
            perProbeTimeoutMs = 10_000L,
            overallDeadlineMs = 300_000L,
            quietAfterFirstMs = 30_000L,
            targetSuccesses = 0,
            earlyExitFirst = false,
            fullSubnet = true,
            samplePerCidr = 0
        )
        VERIFIED -> ScanStrategy(
            concurrency = 16,
            perProbeTimeoutMs = 5_000L,
            overallDeadlineMs = 60_000L,
            quietAfterFirstMs = 8_000L,
            targetSuccesses = 4,
            earlyExitFirst = false,
            fullSubnet = false,
            samplePerCidr = 48
        )
        IRONCLAD -> ScanStrategy(
            concurrency = 4,
            perProbeTimeoutMs = 15_000L,
            overallDeadlineMs = 180_000L,
            quietAfterFirstMs = 15_000L,
            targetSuccesses = 3,
            earlyExitFirst = false,
            fullSubnet = false,
            samplePerCidr = 140
        )
    }

    companion object {
        const val STEALTH = "stealth"

        fun parse(value: String?): ScanMode = when (value?.trim()?.lowercase(Locale.ROOT)) {
            "turbo", "fast" -> TURBO
            "thorough", "deep", "pro" -> THOROUGH
            "verified", "proven", STEALTH, "quiet" -> VERIFIED
            "ironclad", "real", "verify", "guaranteed" -> IRONCLAD
            else -> BALANCED
        }
    }
}

object WarpGateways {

    val MASQUE_DOCUMENTED_CIDRS_V4: List<String> = listOf(
        "162.159.197.0/24",
        "162.159.198.0/24"
    )

    val MASQUE_DOH_CIDRS_V4: List<String> = listOf(
        "162.159.36.0/24",
        "162.159.46.0/24"
    )

    val MASQUE_CIDRS_V4: List<String> = listOf(
        "162.159.196.0/24",
        "162.159.195.0/24",
        "162.159.192.0/24",
        "162.159.193.0/24",
        "162.159.204.0/24",
        "162.159.197.0/24",
        "162.159.198.0/24",
        "162.159.199.0/24",
        "172.65.251.0/24",
        "188.114.96.0/24",
        "188.114.97.0/24",
        "188.114.98.0/24",
        "188.114.99.0/24",
        "162.159.36.0/24",
        "162.159.46.0/24"
    )

    val MASQUE_SEEDS: List<String> = listOf(
        "162.159.196.1",
        "162.159.195.1",
        "162.159.192.1",
        "162.159.197.3",
        "162.159.197.1",
        "162.159.198.2",
        "162.159.198.1",
        "162.159.193.1",
        "162.159.199.2",
        "162.159.197.2"
    )


    val MASQUE_GATEWAYS_V4: List<String> = listOf(
        "162.159.198.183", "162.159.198.206", "162.159.198.226", "162.159.198.125", "162.159.198.72", "162.159.198.89",
        "162.159.198.198", "162.159.198.131", "162.159.198.245", "162.159.198.114", "162.159.198.31", "162.159.198.60",
        "162.159.198.4", "162.159.198.65", "162.159.198.33", "162.159.198.86", "162.159.198.244", "162.159.198.123",
        "162.159.198.233", "162.159.198.69", "162.159.198.255", "162.159.198.176", "162.159.198.186", "162.159.198.63",
        "162.159.198.37", "162.159.198.169", "162.159.198.147", "162.159.198.120", "162.159.198.135", "162.159.198.54",
        "162.159.198.234", "162.159.198.109", "162.159.198.175", "162.159.198.231", "162.159.198.219", "162.159.198.216",
        "162.159.198.64", "162.159.198.250", "162.159.198.184", "162.159.198.74", "162.159.198.241", "162.159.198.213",
        "162.159.198.232", "162.159.198.75", "162.159.198.77", "162.159.198.172", "162.159.198.145", "162.159.198.36",
        "162.159.198.124", "162.159.198.80", "162.159.198.192", "162.159.198.82", "162.159.198.137", "162.159.198.141",
        "162.159.198.48", "162.159.198.71", "162.159.198.227", "162.159.198.207", "162.159.198.49", "162.159.198.178",
        "162.159.198.197", "162.159.198.203", "162.159.198.204", "162.159.198.205", "162.159.198.195", "162.159.198.230",
        "162.159.198.202", "162.159.198.53", "162.159.198.79", "162.159.198.58", "162.159.198.35", "162.159.198.239",
        "162.159.198.116", "162.159.198.127", "162.159.198.240", "162.159.199.87", "162.159.199.117", "162.159.199.48",
        "162.159.199.217", "162.159.199.65", "162.159.199.198", "162.159.199.47", "162.159.199.103", "162.159.199.133",
        "162.159.199.151", "162.159.199.195", "162.159.199.73", "162.159.199.156", "162.159.199.247", "162.159.199.127",
        "162.159.199.158", "162.159.199.208", "162.159.199.82", "162.159.199.213", "162.159.199.70", "162.159.199.243",
        "162.159.199.204", "162.159.199.154", "162.159.199.240", "162.159.199.236", "162.159.199.126", "162.159.199.186",
        "162.159.199.188", "162.159.199.187", "162.159.199.124", "162.159.199.43", "162.159.199.102", "162.159.199.60",
        "162.159.199.219", "162.159.199.163", "162.159.199.193", "162.159.199.135", "162.159.199.110", "162.159.199.94",
        "162.159.199.136", "162.159.199.233", "162.159.199.77", "162.159.199.241", "162.159.199.223", "162.159.199.120",
        "162.159.199.38", "162.159.199.75", "162.159.199.57", "162.159.199.118", "162.159.199.50", "162.159.199.76",
        "162.159.199.58", "162.159.199.145", "162.159.199.81", "162.159.199.54", "162.159.199.234", "162.159.199.157",
        "162.159.199.121", "162.159.199.246", "162.159.199.182", "162.159.199.1", "162.159.199.251", "162.159.199.35",
        "162.159.199.179", "162.159.199.147", "162.159.199.137", "162.159.199.49", "162.159.199.138", "162.159.199.116",
        "162.159.199.172", "162.159.199.42", "162.159.199.160", "162.159.199.88", "162.159.199.212", "162.159.199.174",
        "162.159.199.79", "162.159.199.105", "162.159.199.130", "162.159.199.252", "162.159.199.238", "162.159.199.248",
        "162.159.199.125", "162.159.199.62", "162.159.199.34", "162.159.199.239", "162.159.199.84", "162.159.199.104",
        "162.159.199.196", "162.159.199.72", "162.159.199.97", "162.159.199.74", "162.159.199.229", "162.159.199.159",
        "162.159.199.192", "162.159.199.201", "162.159.199.44", "162.159.199.222", "162.159.199.142", "162.159.199.78",
        "162.159.199.235", "162.159.199.168", "162.159.199.162", "162.159.199.39", "162.159.199.209", "162.159.199.111",
        "162.159.199.139", "162.159.199.113", "162.159.199.215", "162.159.199.245", "162.159.199.86", "162.159.199.46",
        "162.159.199.180", "162.159.199.66", "162.159.199.173", "162.159.199.53", "162.159.199.216", "162.159.199.237",
        "162.159.199.114", "162.159.199.109", "162.159.199.214", "162.159.199.190", "162.159.199.106", "162.159.199.100",
        "162.159.199.92", "162.159.199.96", "162.159.199.61", "162.159.199.108", "162.159.199.64", "162.159.199.101",
        "162.159.199.140", "162.159.199.123", "162.159.199.112", "162.159.199.199", "162.159.199.225", "162.159.199.83",
        "162.159.199.69", "162.159.199.90", "162.159.199.153", "162.159.199.115", "162.159.199.149", "162.159.199.36",
        "162.159.199.224", "162.159.199.155", "162.159.199.37", "162.159.199.52", "162.159.199.63", "162.159.199.164",
        "162.159.199.253", "162.159.199.141", "162.159.199.242", "162.159.199.89", "162.159.199.67", "162.159.199.185",
        "162.159.199.98", "162.159.199.167", "162.159.199.0", "162.159.199.176", "162.159.199.189", "162.159.199.218",
        "162.159.199.211", "162.159.199.221", "162.159.199.220", "162.159.199.231", "162.159.199.230", "162.159.199.206",
        "162.159.199.175", "162.159.199.184", "162.159.199.203", "162.159.199.255", "162.159.199.171", "162.159.199.45",
        "162.159.199.228", "162.159.199.177", "162.159.199.165", "162.159.199.122", "162.159.199.99", "162.159.199.183",
        "162.159.199.161", "162.159.199.144", "162.159.199.119", "162.159.199.128", "162.159.199.146", "162.159.199.148",
        "162.159.199.68", "162.159.199.56", "162.159.199.95", "162.159.199.55", "162.159.199.197", "162.159.199.41",
        "162.159.199.194", "162.159.199.226", "162.159.199.134", "162.159.199.249", "162.159.199.232", "162.159.199.227",
        "162.159.199.191", "162.159.199.150", "162.159.199.170", "162.159.199.202", "162.159.199.169", "162.159.199.207",
        "162.159.199.166", "162.159.199.250", "162.159.199.210", "162.159.199.181", "162.159.199.132", "162.159.199.129",
        "162.159.199.107", "162.159.199.71", "162.159.199.152", "162.159.199.91", "162.159.199.131", "162.159.199.205",
        "162.159.199.85", "162.159.199.59", "162.159.199.51", "162.159.199.143", "162.159.199.244", "162.159.199.254",
        "162.159.199.178", "162.159.199.200", "162.159.199.93"
    )

    val MASQUE_VERIFIED_GATEWAYS: List<String> = listOf(
        "162.159.199.1",
        "162.159.199.2",
        "162.159.198.2",
        "162.159.198.1"
    )

    val MASQUE_ALT_PORTS: List<Int> = listOf(1701, 8095, 500, 4500)


    val MASQUE_PORTS: List<Int> = listOf(443, 500, 1701, 4500, 4443, 8443, 8095)

    val MASQUE_CIDRS_V6: List<String> = listOf(
        "2606:4700:d0::/48",
        "2606:4700:102::/48",
        "2606:4700:d1::/48",
        "2606:4700:103::/48"
    )

    val MASQUE_ZT_CIDRS_V4: List<String> = listOf("162.159.197.0/24")
    val MASQUE_ZT_CIDRS_V6: List<String> = listOf("2606:4700:102::/48")

    val MASQUE_SEEDS_V6: List<String> = listOf(
        "2606:4700:103::1",
        "2606:4700:d0::a29f:c602",
        "2606:4700:d1::a29f:c602",
        "2606:4700:d0::a29f:c601",
        "2606:4700:d0::a29f:c001"
    )

    val MASQUE_GATEWAYS_V6: List<String> = listOf("2606:4700:103::1")
    val MASQUE_WARP_CIDRS_V6: List<String> = listOf("2606:4700:103::/48")

    fun prioritize(all: List<String>, first: List<String>, team: Boolean): List<String> {
        if (!team) return all
        val out = ArrayList<String>(all.size)
        for (entry in first) {
            if (entry in all && entry !in out) out.add(entry)
        }
        for (entry in all) {
            if (entry !in out) out.add(entry)
        }
        return out
    }

    fun leaveOut(candidates: List<Pair<String, Int>>, avoidIps: Set<String>): List<Pair<String, Int>> {
        if (avoidIps.isEmpty()) return candidates
        val canonicalAvoid = avoidIps.mapNotNull { WarpEndpoint.of(it, "443")?.host ?: it.trim().takeIf(String::isNotEmpty) }.toSet()
        return candidates.filter { (ip, _) ->
            val canon = WarpEndpoint.of(ip, "443")?.host ?: ip
            canon !in canonicalAvoid && ip !in canonicalAvoid
        }
    }

    internal fun prioritizePreferredPeer(
        candidates: List<Pair<String, Int>>,
        preferredPeer: String?,
        ipScan: IpScan,
        avoidIps: Set<String> = emptySet()
    ): List<Pair<String, Int>> {
        val endpoint = WarpEndpoint.parse(preferredPeer) ?: return candidates
        val isV6 = ':' in endpoint.host
        if ((isV6 && !ipScan.wantV6) || (!isV6 && !ipScan.wantV4)) return candidates
        val peer = endpoint.host to endpoint.port
        if (leaveOut(listOf(peer), avoidIps).isEmpty()) return candidates
        return listOf(peer) + candidates.filterNot { it == peer }
    }


    fun buildCandidates(
        strategy: ScanStrategy,
        ports: List<Int> = MASQUE_PORTS,
        ipScan: IpScan = IpScan.V4,
        team: Boolean = false,
        rng: Random = Random.Default
    ): List<Pair<String, Int>> {
        val effectivePorts = if (ports.isEmpty()) MASQUE_PORTS else ports
        val primary = effectivePorts.first()
        val out = ArrayList<Pair<String, Int>>()
        val seen = HashSet<Pair<String, Int>>()

        val (v4Seeds, ranges4) = if (team) {
            MASQUE_SEEDS to prioritize(MASQUE_CIDRS_V4, MASQUE_ZT_CIDRS_V4, team = true)
        } else {
            MASQUE_GATEWAYS_V4 to emptyList()
        }

        val (v6Seeds, ranges6) = if (team) {
            MASQUE_SEEDS_V6 to prioritize(MASQUE_CIDRS_V6, MASQUE_ZT_CIDRS_V6, team = true)
        } else {
            MASQUE_GATEWAYS_V6 to MASQUE_WARP_CIDRS_V6
        }

        val canonV6Seeds = v6Seeds.mapNotNull { WarpEndpoint.of(it, "443")?.host }

        if (ipScan.wantV4) {
            for (ip in v4Seeds) {
                val entry = ip to primary
                if (seen.add(entry)) out.add(entry)
            }
            if (ranges4.isNotEmpty()) {
                val cidrHosts = ranges4.map { cidr ->
                    if (strategy.fullSubnet) enumerateCidrV4(cidr) else sampleCidrV4(cidr, strategy.samplePerCidr, rng)
                }
                val maxLen = cidrHosts.maxOfOrNull { it.size } ?: 0
                for (i in 0 until maxLen) {
                    for (hosts in cidrHosts) {
                        if (i < hosts.size) {
                            val entry = hosts[i] to primary
                            if (seen.add(entry)) out.add(entry)
                        }
                    }
                }
            }
        }

        if (ipScan.wantV6) {
            for (ip in canonV6Seeds) {
                val entry = ip to primary
                if (seen.add(entry)) out.add(entry)
            }
            val per = if (strategy.samplePerCidr == 0) 96 else strategy.samplePerCidr
            val cidr6 = ranges6.map { cidr -> sampleCidrV6(cidr, per, MASQUE_CIDRS_V4, rng) }
            val max6 = cidr6.maxOfOrNull { it.size } ?: 0
            for (i in 0 until max6) {
                for (hosts in cidr6) {
                    if (i < hosts.size) {
                        val entry = hosts[i] to primary
                        if (seen.add(entry)) out.add(entry)
                    }
                }
            }
        }

        if (ipScan.wantV4) {
            for (ip in v4Seeds) {
                for (port in effectivePorts) {
                    if (port != primary) {
                        val entry = ip to port
                        if (seen.add(entry)) out.add(entry)
                    }
                }
            }
        }

        if (ipScan.wantV6) {
            for (ip in canonV6Seeds) {
                for (port in effectivePorts) {
                    if (port != primary) {
                        val entry = ip to port
                        if (seen.add(entry)) out.add(entry)
                    }
                }
            }
        }

        return out
    }

    internal fun parseCidrV4(cidr: String): Pair<Long, Int>? {
        val parts = cidr.split('/')
        if (parts.size != 2) return null
        val prefix = parts[1].toIntOrNull()?.takeIf { it in 0..32 } ?: return null
        val addr = runCatching { InetAddress.getByName(parts[0]) as? Inet4Address }.getOrNull() ?: return null
        val b = addr.address
        val value = ((b[0].toLong() and 0xFFL) shl 24) or
            ((b[1].toLong() and 0xFFL) shl 16) or
            ((b[2].toLong() and 0xFFL) shl 8) or
            (b[3].toLong() and 0xFFL)
        return value to prefix
    }

    internal fun formatIpv4Long(value: Long): String =
        "${(value ushr 24) and 0xFF}.${(value ushr 16) and 0xFF}.${(value ushr 8) and 0xFF}.${value and 0xFF}"

    internal fun enumerateCidrV4(cidr: String): List<String> {
        val (base, prefix) = parseCidrV4(cidr) ?: return emptyList()
        val hostBits = 32 - prefix
        if (hostBits == 0) return listOf(formatIpv4Long(base))
        if (hostBits > 12) return emptyList()
        val size = 1L shl hostBits
        return (1L until (size - 1L)).map { off -> formatIpv4Long(base + off) }
    }

    internal fun sampleCidrV4(cidr: String, n: Int, rng: Random = Random.Default): List<String> {
        val (base, prefix) = parseCidrV4(cidr) ?: return emptyList()
        val hostBits = 32 - prefix
        val size = if (hostBits >= 32) 0xFFFFFFFFL else (1L shl hostBits)
        if (size <= 2L) return listOf(formatIpv4Long(base))
        val usable = size - 2L
        val want = minOf(n.toLong(), usable).toInt()
        val chosen = HashSet<Long>(want)
        val out = ArrayList<String>(want)
        while (out.size < want) {
            val off = 1L + rng.nextLong(usable)
            if (chosen.add(off)) {
                out.add(formatIpv4Long(base + off))
            }
        }
        return out
    }

    internal fun sampleCidrV6(
        cidr: String,
        n: Int,
        v4Cidrs: List<String>,
        rng: Random = Random.Default
    ): List<String> {
        val parts = cidr.split('/')
        if (parts.size != 2) return emptyList()
        val prefix = parts[1].toIntOrNull()?.takeIf { it in 0..128 } ?: return emptyList()
        val addr = runCatching { InetAddress.getByName(parts[0]) as? Inet6Address }.getOrNull() ?: return emptyList()
        val baseBytes = addr.address
        if (128 - prefix == 0) {
            return listOfNotNull(WarpEndpoint.of(addr.hostAddress, "443")?.host)
        }
        val parsedV4 = v4Cidrs.mapNotNull(::parseCidrV4)
        val out = ArrayList<String>(n)
        repeat(n) {
            val bytes = baseBytes.copyOf()
            val embedded: Long = if (parsedV4.isEmpty()) {
                rng.nextInt().toLong() and 0xFFFFFFFFL
            } else {
                val (b, p) = parsedV4[rng.nextInt(parsedV4.size)]
                val hostBits = 32 - p
                val host = if (hostBits == 0) 0L else (rng.nextInt().toLong() and ((1L shl hostBits) - 1L))
                (b or host) and 0xFFFFFFFFL
            }
            bytes[12] = ((embedded ushr 24) and 0xFFL).toByte()
            bytes[13] = ((embedded ushr 16) and 0xFFL).toByte()
            bytes[14] = ((embedded ushr 8) and 0xFFL).toByte()
            bytes[15] = (embedded and 0xFFL).toByte()
            val ipText = InetAddress.getByAddress(bytes).hostAddress
            val canonical = WarpEndpoint.of(ipText, "443")?.host ?: ipText
            if (canonical != null) out.add(canonical)
        }
        return out
    }
}

