package com.colorhurry.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

/** The port of the protocol tests in `crates/core/src/protocol.rs` and `crates/shell/src/radio.rs`. */
class ProtocolTest {
    @Test
    fun roundtrip() {
        val payload = Protocol.encodeColor(2, Color.Orange)!!
        assertEquals(ReceivedColor(2, Color.Orange), Protocol.decodeColor(payload))
    }

    @Test
    fun rejectsBadMagic() = assertNull(Protocol.decodeColor(bytes('X'.code, 4, 3, 0, 1)))

    @Test
    fun rejectsV3RgbShaped() = assertNull(Protocol.decodeColor(bytes('S'.code, 3, 3, 0, 255, 0, 0)))

    @Test
    fun rejectsBadChannel() {
        assertNull(Protocol.encodeColor(5, Color.Red))
        assertNull(Protocol.decodeColor(bytes('S'.code, 4, 3, 5, 1)))
    }

    @Test
    fun rejectsBadColorIndex() = assertNull(Protocol.decodeColor(bytes('S'.code, 4, 3, 0, 10)))

    @Test
    fun wireConstants() {
        assertEquals(0x239A, Protocol.COMPANY_ID)
        assertEquals(4, Protocol.VERSION)
        assertEquals(5, Protocol.PAYLOAD_LEN)
        assertContentEquals(bytes(0x53, 4, 3, 2, 1), Protocol.encodeColor(2, Color.Red))
    }

    @Test
    fun advertisingRoundtrip() {
        val adv = Advertising.build(3, Color.Blue)!!
        assertEquals(ReceivedColor(3, Color.Blue), Advertising.parseColor(adv))
        assertEquals(3 + 10 + 9, adv.size)
    }

    @Test
    fun advertisingSkipsForeignStructures() {
        val adv = bytes(2, 0x01, 0x06, 4, 0xFF, 0x4C, 0x00, 0x02) + Advertising.build(1, Color.Pink)!!
        assertEquals(ReceivedColor(1, Color.Pink), Advertising.parseColor(adv))
        assertNull(Advertising.parseColor(bytes(2, 0x01, 0x06)))
        assertNull(Advertising.parseColor(bytes(9, 0xFF)))
    }

    @Test
    fun manufacturerDataAsCoreBluetoothReportsIt() {
        val data = Advertising.manufacturerData(4, Color.Green)!!
        assertContentEquals(bytes(0x9A, 0x23, 0x53, 4, 3, 4, 5), data)
        assertEquals(ReceivedColor(4, Color.Green), Advertising.colorFromManufacturerData(data))
    }

    @Test
    fun explosionSweep() {
        val steps = Tones.explosion().steps
        assertEquals(10, steps.size)
        assertEquals(180, steps.first().hz)
        assertEquals(45, steps.last().hz)
        assertEquals(1000, Tones.explosion().totalMs)
    }
}
