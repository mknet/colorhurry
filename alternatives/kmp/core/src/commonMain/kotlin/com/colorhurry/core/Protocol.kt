package com.colorhurry.core

/** A color that a Picker announced on a channel. */
public data class ReceivedColor(val channel: Int, val color: Color)

/** BLE manufacturer payload (after the company ID). One encoder and decoder for all shells. */
public object Protocol {
    public const val COMPANY_ID: Int = 0x239A
    public const val MAGIC: Int = 'S'.code

    /** Named color index on the wire (not RGB). */
    public const val VERSION: Int = 4
    public const val CMD_COLOR: Int = 0x03

    /** `[magic, version, opcode, channel, color_index]` */
    public const val PAYLOAD_LEN: Int = 5

    public fun encodeColor(channel: Int, color: Color): ByteArray? {
        if (channel !in 0 until CHANNELS) return null
        return byteArrayOf(MAGIC.toByte(), VERSION.toByte(), CMD_COLOR.toByte(), channel.toByte(), color.index.toByte())
    }

    public fun decodeColor(payload: ByteArray): ReceivedColor? {
        if (payload.size < PAYLOAD_LEN) return null
        val b = IntArray(PAYLOAD_LEN) { payload[it].toInt() and 0xFF }
        if (b[0] != MAGIC || b[1] != VERSION || b[2] != CMD_COLOR) return null
        val channel = b[3]
        if (channel >= CHANNELS) return null
        val color = Color.fromIndex(b[4]) ?: return null
        return ReceivedColor(channel, color)
    }
}
