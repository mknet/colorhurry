package com.colorhurry.runtime

import com.colorhurry.core.Advertising
import com.colorhurry.core.BleOp
import kotlin.concurrent.Volatile

/** What a BLE scanner reports about the Bluetooth adapter. */
public enum class BluetoothState { On, Off, Unauthorized, Unsupported, Unknown }

/** Receives what a [BleScanner] sees. */
public interface ScanListener {
    /** CoreBluetooth manufacturer data: company ID (little endian) + payload. */
    public fun onManufacturerData(data: ByteArray)

    public fun onState(state: BluetoothState)
}

/**
 * A BLE central that only listens: CoreBluetooth in Kotlin/Native for the Apple
 * apps, the same code as a dylib over JNA for the Compose Mac app.
 */
public interface BleScanner {
    public val state: BluetoothState

    public fun startScan()

    public fun stopScan()

    public fun close() {}
}

/**
 * The radio of a platform that can scan but not advertise manufacturer data:
 * CoreBluetooth on iOS, macOS and watchOS. It maps the core's radio ops onto a
 * [BleScanner] and reports why it cannot be Picker. The port of the radio part
 * of `BleService.swift`.
 */
public class CallerOnlyRadio(
    private val listener: RadioListener,
    private val platformName: String,
    scanner: (ScanListener) -> BleScanner,
) : Radio {
    override val canBroadcast: Boolean = false

    @Volatile private var wantScan = false
    private var pickerChannel: Int? = null

    private val scanner: BleScanner = scanner(
        object : ScanListener {
            override fun onManufacturerData(data: ByteArray) {
                // The core decodes the payload; the shell only hands it over.
                Advertising.colorFromManufacturerData(data)?.let(listener::onColor)
            }

            override fun onState(state: BluetoothState) {
                when (state) {
                    BluetoothState.On -> if (wantScan) startScan()
                    BluetoothState.Off -> listener.onStatus("Bluetooth off")
                    BluetoothState.Unauthorized -> listener.onStatus("Bluetooth permission denied")
                    BluetoothState.Unsupported -> listener.onStatus("No Bluetooth LE here (simulator?): play against a board on a device")
                    BluetoothState.Unknown -> Unit
                }
            }
        },
    )

    override fun apply(op: BleOp) {
        when (op) {
            BleOp.Off -> {
                stopScan()
                listener.onStatus("BLE off")
            }
            is BleOp.Picker -> {
                pickerChannel = op.channel
                stopScan()
                listener.onStatus("Picker ch${op.channel}: $platformName cannot advertise manufacturer data; use a CPB (or Android) as Picker")
            }
            is BleOp.Caller -> {
                pickerChannel = null
                startScan()
                listener.onStatus("Caller ch${op.channel} scanning for ${op.color}…")
            }
            is BleOp.Broadcast -> listener.onStatus(
                when (val color = op.color) {
                    null -> pickerChannel?.let { "Picker ch$it: selecting (not broadcasting)" } ?: "Broadcast cleared"
                    else -> "Cannot broadcast $color from $platformName (no manufacturer AD). Pair with a CPB Picker instead."
                },
            )
        }
    }

    private fun startScan() {
        wantScan = true
        if (scanner.state != BluetoothState.On) {
            listener.onStatus("Turn Bluetooth on")
            return
        }
        scanner.startScan()
    }

    private fun stopScan() {
        wantScan = false
        scanner.stopScan()
    }

    override fun close() {
        stopScan()
        scanner.close()
    }
}
