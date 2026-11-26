package com.colorhurry.desktop

import com.colorhurry.core.Advertising
import com.colorhurry.core.BleOp
import com.colorhurry.core.Color
import com.colorhurry.runtime.Radio
import com.colorhurry.runtime.RadioListener
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

/**
 * The simulated radio of `crates/sim/src/net.rs`, byte for byte: a packet is the
 * BLE advertising data of a board Picker ([Advertising.build]).
 *
 * Local: every simulator binds one port of 47470..47485 on 127.0.0.1 and a Picker
 * sends to all others every 50 ms. LAN (`--lan`): also the multicast group
 * 239.255.71.72:47486. Rust and KMP simulators therefore play together.
 */
class UdpRadio(private val listener: RadioListener, lan: Boolean) : Radio {
    private enum class Mode { Off, Picker, Caller }

    override val canBroadcast: Boolean = true

    private val local: DatagramSocket
    val port: Int
    private val multicast: MulticastSocket?

    @Volatile private var mode = Mode.Off
    @Volatile private var channel = 0
    @Volatile private var color: Color? = null
    @Volatile private var running = true

    init {
        val bound = (BASE_PORT until BASE_PORT + PORTS).firstNotNullOfOrNull { p ->
            runCatching { DatagramSocket(InetSocketAddress(InetAddress.getLoopbackAddress(), p)) }.getOrNull()?.let { it to p }
        } ?: error("no free UDP port in $BASE_PORT..${BASE_PORT + PORTS - 1}")
        local = bound.first.apply { soTimeout = 10 }
        port = bound.second
        multicast = if (lan) runCatching {
            MulticastSocket(GROUP_PORT).apply {
                reuseAddress = true
                @Suppress("DEPRECATION")
                joinGroup(GROUP)
                timeToLive = 1
                soTimeout = 1
            }
        }.onFailure { System.err.println("LAN radio not available (${it.message}), local only") }.getOrNull() else null
        thread(name = "radio", isDaemon = true) { loop() }
    }

    override fun apply(op: BleOp) {
        when (op) {
            BleOp.Off -> {
                mode = Mode.Off
                color = null
                listener.onStatus("Radio off (UDP port $port)")
            }
            is BleOp.Picker -> {
                mode = Mode.Picker
                channel = op.channel
                listener.onStatus("Picker ch${op.channel} on UDP port $port: Apply sends the color")
            }
            is BleOp.Caller -> {
                // Like the board: receive every color, the core decides what matches.
                mode = Mode.Caller
                color = null
                listener.onStatus("Caller ch${op.channel} listening on UDP port $port for ${op.color}")
            }
            is BleOp.Broadcast -> {
                color = op.color
                listener.onStatus(op.color?.let { "Picker ch$channel sends $it" } ?: "Picker ch$channel: selecting (not sending)")
            }
        }
    }

    override fun close() {
        running = false
    }

    private fun loop() {
        var lastSend = 0L
        val buf = ByteArray(64)
        while (running) {
            val now = System.currentTimeMillis()
            val c = color
            if (mode == Mode.Picker && c != null && now - lastSend >= SEND_EVERY_MS) {
                Advertising.build(channel, c)?.let { adv ->
                    for (p in BASE_PORT until BASE_PORT + PORTS) {
                        if (p != port) runCatching { local.send(DatagramPacket(adv, adv.size, InetAddress.getLoopbackAddress(), p)) }
                    }
                    multicast?.let { m -> runCatching { m.send(DatagramPacket(adv, adv.size, GROUP, GROUP_PORT)) } }
                }
                lastSend = now
            }
            val packets = mutableListOf<ByteArray>()
            // The local socket waits up to 10 ms, which paces this loop.
            receive(local, buf)?.let(packets::add)
            multicast?.let { m -> while (true) packets += receive(m, buf) ?: break }
            if (mode == Mode.Caller) packets.forEach { p -> Advertising.parseColor(p)?.let(listener::onColor) }
        }
        local.close()
        multicast?.close()
    }

    private fun receive(socket: DatagramSocket, buf: ByteArray): ByteArray? = try {
        val packet = DatagramPacket(buf, buf.size)
        socket.receive(packet)
        packet.data.copyOf(packet.length)
    } catch (_: SocketTimeoutException) {
        null
    } catch (_: Exception) {
        null
    }

    companion object {
        const val BASE_PORT = 47470
        const val PORTS = 16
        const val GROUP_PORT = BASE_PORT + PORTS
        const val SEND_EVERY_MS = 50L
        val GROUP: InetAddress = InetAddress.getByName("239.255.71.72")
    }
}
