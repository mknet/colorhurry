package com.colorhurry.apple

import com.colorhurry.core.Advertising
import com.colorhurry.core.BleOp
import com.colorhurry.runtime.Radio
import com.colorhurry.runtime.RadioListener
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreBluetooth.CBAdvertisementDataManufacturerDataKey
import platform.CoreBluetooth.CBCentralManager
import platform.CoreBluetooth.CBCentralManagerDelegateProtocol
import platform.CoreBluetooth.CBCentralManagerScanOptionAllowDuplicatesKey
import platform.CoreBluetooth.CBManagerStatePoweredOff
import platform.CoreBluetooth.CBManagerStatePoweredOn
import platform.CoreBluetooth.CBManagerStateUnauthorized
import platform.CoreBluetooth.CBManagerStateUnsupported
import platform.CoreBluetooth.CBPeripheral
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.darwin.NSObject
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

/**
 * Central-only BLE on iOS, macOS and watchOS: scans the manufacturer data of
 * board and Android Pickers. CoreBluetooth cannot advertise manufacturer data,
 * so the Apple apps are Caller only. The port of `BleService.swift`, in Kotlin.
 */
internal class AppleRadio(
    private val listener: RadioListener,
    private val platformName: String,
) : Radio {
    override val canBroadcast: Boolean = false

    // A Kotlin class cannot extend both NSObject and a Kotlin interface, so
    // the CoreBluetooth delegate is its own object.
    private val delegate = Delegate()
    private val central = CBCentralManager(delegate = delegate, queue = null)
    private var wantScan = false
    private var pickerChannel: Int? = null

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
        if (central.state != CBManagerStatePoweredOn) {
            listener.onStatus("Turn Bluetooth on")
            return
        }
        central.scanForPeripheralsWithServices(null, mapOf(CBCentralManagerScanOptionAllowDuplicatesKey to true))
    }

    private fun stopScan() {
        wantScan = false
        if (central.isScanning()) central.stopScan()
    }

    override fun close() = stopScan()

    private inner class Delegate : NSObject(), CBCentralManagerDelegateProtocol {
        override fun centralManagerDidUpdateState(central: CBCentralManager) {
            when (central.state) {
                CBManagerStatePoweredOn -> if (wantScan) startScan()
                CBManagerStatePoweredOff -> listener.onStatus("Bluetooth off")
                CBManagerStateUnauthorized -> listener.onStatus("Bluetooth permission denied")
                CBManagerStateUnsupported -> listener.onStatus("No Bluetooth LE here (simulator?): play against a board on a device")
                else -> listener.onStatus("Bluetooth state ${central.state}")
            }
        }

        override fun centralManager(
            central: CBCentralManager,
            didDiscoverPeripheral: CBPeripheral,
            advertisementData: Map<Any?, *>,
            RSSI: NSNumber,
        ) {
            val data = advertisementData[CBAdvertisementDataManufacturerDataKey] as? NSData ?: return
            // CoreBluetooth manufacturer data = company ID (little endian) + payload; the core decodes it.
            Advertising.colorFromManufacturerData(data.toByteArray())?.let(listener::onColor)
        }
    }
}
