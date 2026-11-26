package com.colorhurry.core

/**
 * Raw BLE advertising data: build and parse the Color Hurry advertisement.
 *
 * The port of `crates/shell/src/radio.rs`. The desktop simulator sends exactly
 * these bytes over UDP, as the Rust simulator does.
 */
public object Advertising {
    public const val AD_TYPE_FLAGS: Int = 0x01
    public const val AD_TYPE_SHORT_NAME: Int = 0x08
    public const val AD_TYPE_MANUFACTURER: Int = 0xFF
    public const val SHORT_NAME: String = "ColHurry"

    /** Max length of legacy advertising data. */
    public const val ADV_MAX: Int = 31

    /** Find the Color Hurry color in a list of AD structures `[len, type, data...]`. */
    public fun parseColor(data: ByteArray): ReceivedColor? {
        var i = 0
        while (i < data.size) {
            val len = data[i].toInt() and 0xFF
            if (len == 0 || i + 1 + len > data.size) break
            val type = data[i + 1].toInt() and 0xFF
            if (type == AD_TYPE_MANUFACTURER && len >= 2 + Protocol.PAYLOAD_LEN) {
                val ad = data.copyOfRange(i + 2, i + 1 + len)
                val company = (ad[0].toInt() and 0xFF) or ((ad[1].toInt() and 0xFF) shl 8)
                if (company == Protocol.COMPANY_ID) return Protocol.decodeColor(ad.copyOfRange(2, ad.size))
            }
            i += len + 1
        }
        return null
    }

    /** The advertising data of a Picker: flags, short name and the color. */
    public fun build(channel: Int, color: Color): ByteArray? {
        val payload = Protocol.encodeColor(channel, color) ?: return null
        val name = SHORT_NAME.encodeToByteArray()
        val out = ArrayList<Byte>(ADV_MAX)
        fun push(vararg bytes: Int) = bytes.forEach { out += it.toByte() }
        push(2, AD_TYPE_FLAGS, 0x06)
        push(1 + name.size, AD_TYPE_SHORT_NAME)
        name.forEach { out += it }
        push(1 + 2 + Protocol.PAYLOAD_LEN, AD_TYPE_MANUFACTURER, Protocol.COMPANY_ID and 0xFF, Protocol.COMPANY_ID shr 8)
        payload.forEach { out += it }
        return out.toByteArray()
    }

    /** Company ID (little endian) + payload, the form CoreBluetooth reports. */
    public fun manufacturerData(channel: Int, color: Color): ByteArray? {
        val payload = Protocol.encodeColor(channel, color) ?: return null
        return byteArrayOf((Protocol.COMPANY_ID and 0xFF).toByte(), (Protocol.COMPANY_ID shr 8).toByte()) + payload
    }

    /** Payload of CoreBluetooth manufacturer data (company ID first), if it is ours. */
    public fun colorFromManufacturerData(data: ByteArray): ReceivedColor? {
        if (data.size < 2) return null
        val company = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        if (company != Protocol.COMPANY_ID) return null
        return Protocol.decodeColor(data.copyOfRange(2, data.size))
    }
}
