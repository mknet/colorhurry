package com.colorhurry.desktop

import com.colorhurry.core.Advertising
import com.colorhurry.core.Color
import com.colorhurry.core.Palette
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ScriptTest {
    @Test
    fun readsTheScriptsOfTheRustSimulator() {
        val lines = parseScript(
            """
            expect screen modeselect
            press a
            press b                 # step 5 = Caller on channel 4
            expect led 9 #ff7800    # Orange
            hold b 300
            wait 4000
            quit
            """.trimIndent(),
        )
        assertEquals(7, lines.size)
        assertEquals(Command.Expect(Check.Led(9, "#ff7800")), lines[3].second)
    }

    @Test
    fun boardEntropyStartsWithOrangeAsInTheRustSimulator() = runBlocking {
        assertEquals(Color.Orange, Palette.colorFromEntropy(BoardEntropy().random()))
    }

    @Test
    fun advertisingDataIsTheBoardFormat() {
        // flags, short name "ColHurry", manufacturer data 0x239A + payload v4
        val adv = Advertising.build(4, Color.Orange)!!
        assertEquals("02 01 06 09 08 43 6f 6c 48 75 72 72 79 08 ff 9a 23 53 04 03 04 02", adv.joinToString(" ") { "%02x".format(it) })
    }
}
