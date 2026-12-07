package com.galahad.gambronvpn.core

interface MasqueTunnel {
    val protocolName: String

    @Throws(Exception::class)
    suspend fun connect(
        onPacketReceived: (ByteArray) -> Unit,
        onDisconnected: (Throwable?) -> Unit
    )

    fun sendPacket(packet: ByteArray, length: Int)

    suspend fun measurePingMs(): Int?

    fun close()
}
