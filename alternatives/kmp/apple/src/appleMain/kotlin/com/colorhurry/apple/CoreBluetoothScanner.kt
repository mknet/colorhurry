package com.colorhurry.apple

import com.colorhurry.runtime.BleScanner
import com.colorhurry.runtime.BluetoothState
import com.colorhurry.runtime.ScanListener
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreBluetooth.CBAdvertisementDataManufacturerDataKey
import platform.CoreBluetooth.CBCentralManager
import platform.CoreBluetooth.CBCentralManagerDelegateProtocol
import platform.CoreBluetooth.CBCentralManagerScanOptionAllowDuplicatesKey
import platform.CoreBluetooth.CBManagerState
import platform.CoreBluetooth.CBManagerStatePoweredOff
import platform.CoreBluetooth.CBManagerStatePoweredOn
import platform.CoreBluetooth.CBManagerStateUnauthorized
import platform.CoreBluetooth.CBManagerStateUnsupported
import platform.CoreBluetooth.CBPeripheral
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_t
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

/**
 * CoreBluetooth central for iOS, macOS and watchOS: scans the manufacturer
 * data of board and Android Pickers. CoreBluetooth cannot advertise
 * manufacturer data, so it only listens (see `CallerOnlyRadio`).
 *
 * [queue] is the dispatch queue of the central: the main queue in the apps,
 * an own queue in the Mac dylib, where the JVM owns the main thread.
 */
internal class CoreBluetoothScanner(
    private val listener: ScanListener,
    private val queue: dispatch_queue_t = null,
) : BleScanner {
    // A Kotlin class cannot extend both NSObject and a Kotlin interface, so
    // the CoreBluetooth delegate is its own object.
    private val delegate = Delegate()
    private val central = CBCentralManager(delegate = delegate, queue = queue)

    override val state: BluetoothState get() = central.state.toBluetoothState()

    override fun startScan() = onQueue {
        if (central.state == CBManagerStatePoweredOn) {
            central.scanForPeripheralsWithServices(null, mapOf(CBCentralManagerScanOptionAllowDuplicatesKey to true))
        }
    }

    override fun stopScan() = onQueue {
        if (central.isScanning()) central.stopScan()
    }

    private fun onQueue(block: () -> Unit) {
        val q = queue
        if (q == null) block() else dispatch_async(q, block)
    }

    private inner class Delegate : NSObject(), CBCentralManagerDelegateProtocol {
        override fun centralManagerDidUpdateState(central: CBCentralManager) {
            listener.onState(central.state.toBluetoothState())
        }

        override fun centralManager(
            central: CBCentralManager,
            didDiscoverPeripheral: CBPeripheral,
            advertisementData: Map<Any?, *>,
            RSSI: NSNumber,
        ) {
            val data = advertisementData[CBAdvertisementDataManufacturerDataKey] as? NSData ?: return
            listener.onManufacturerData(data.toByteArray())
        }
    }
}

private fun CBManagerState.toBluetoothState(): BluetoothState = when (this) {
    CBManagerStatePoweredOn -> BluetoothState.On
    CBManagerStatePoweredOff -> BluetoothState.Off
    CBManagerStateUnauthorized -> BluetoothState.Unauthorized
    CBManagerStateUnsupported -> BluetoothState.Unsupported
    else -> BluetoothState.Unknown
}
