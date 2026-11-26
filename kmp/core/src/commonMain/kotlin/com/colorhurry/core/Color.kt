package com.colorhurry.core

/** Platform-free RGB, full palette 0..255. Shells may dim it for hardware. */
public data class Rgb(val r: Int, val g: Int, val b: Int) {
    init {
        require(r in 0..255 && g in 0..255 && b in 0..255) { "RGB channels are 0..255: $r, $g, $b" }
    }

    public companion object {
        public val OFF: Rgb = Rgb(0, 0, 0)
    }
}

/** Named spectrum color. Its index 0..[SPECTRUM_LEN] is the BLE identity (protocol v4). */
public enum class Color {
    White,
    Red,
    Orange,
    Yellow,
    LightGreen,
    Green,
    LightBlue,
    Blue,
    Purple,
    Pink,
    ;

    public val index: Int get() = ordinal

    public companion object {
        public fun fromIndex(index: Int): Color? = entries.getOrNull(index)
    }
}
