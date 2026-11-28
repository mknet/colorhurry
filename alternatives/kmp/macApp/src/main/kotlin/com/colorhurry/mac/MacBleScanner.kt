package com.colorhurry.mac

import com.colorhurry.runtime.BleScanner
import com.colorhurry.runtime.BluetoothState
import com.colorhurry.runtime.ScanListener
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.io.File

/** `libcolorhurryble.dylib`: the C interface of `MacBleBridge.kt` in `:apple`. */
@Suppress("FunctionName")
private interface BleLibrary : Library {
    fun interface DataCallback : Callback {
        fun invoke(data: Pointer?, size: Int)
    }

    fun interface StateCallback : Callback {
        fun invoke(state: Int)
    }

    fun colorhurry_ble_open(onData: DataCallback, onState: StateCallback)

    fun colorhurry_ble_state(): Int

    fun colorhurry_ble_scan(on: Int)

    fun colorhurry_ble_close()
}

/**
 * The CoreBluetooth scanner of the Apple apps, used from the JVM: Kotlin/Native
 * compiled it into a dylib, JNA calls it. The JVM itself has no Bluetooth API.
 */
class MacBleScanner private constructor(
    private val library: BleLibrary,
    listener: ScanListener,
) : BleScanner {
    // JNA keeps only weak references to callbacks; these fields keep them alive.
    private val onData = BleLibrary.DataCallback { data, size ->
        if (data != null && size > 0) listener.onManufacturerData(data.getByteArray(0, size))
    }
    private val onState = BleLibrary.StateCallback { state ->
        listener.onState(BluetoothState.entries.getOrElse(state) { BluetoothState.Unknown })
    }

    init {
        library.colorhurry_ble_open(onData, onState)
    }

    override val state: BluetoothState
        get() = BluetoothState.entries.getOrElse(library.colorhurry_ble_state()) { BluetoothState.Unknown }

    override fun startScan() = library.colorhurry_ble_scan(1)

    override fun stopScan() = library.colorhurry_ble_scan(0)

    override fun close() = library.colorhurry_ble_close()

    companion object {
        private const val NAME = "libcolorhurryble.dylib"

        /** Loads the dylib from the app's resources, or `null` with the reason. */
        fun open(listener: ScanListener): Result<BleScanner> = runCatching {
            val dir = System.getProperty("compose.application.resources.dir")
                ?: error("no app resources (start with `just mac`)")
            val file = File(dir, NAME)
            check(file.isFile) { "$NAME missing in $dir" }
            MacBleScanner(Native.load(file.absolutePath, BleLibrary::class.java), listener)
        }
    }
}

/** No Bluetooth: the game runs, the radio says why it cannot scan. */
class NoBleScanner(private val listener: ScanListener) : BleScanner {
    override val state: BluetoothState = BluetoothState.Unsupported

    override fun startScan() = listener.onState(BluetoothState.Unsupported)

    override fun stopScan() = Unit
}
