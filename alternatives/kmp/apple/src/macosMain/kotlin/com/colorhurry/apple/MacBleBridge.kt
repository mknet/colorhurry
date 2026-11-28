@file:OptIn(ExperimentalForeignApi::class, ExperimentalNativeApi::class, ExperimentalObjCRefinement::class)

package com.colorhurry.apple

import com.colorhurry.runtime.BluetoothState
import com.colorhurry.runtime.ScanListener
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.invoke
import kotlinx.cinterop.usePinned
import platform.darwin.dispatch_queue_create
import kotlin.experimental.ExperimentalNativeApi
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC

/*
 * The C interface of `libcolorhurryble.dylib`, for the Compose Mac app on the
 * JVM (JNA). The JVM has no Bluetooth API, so it borrows the CoreBluetooth
 * scanner of the Apple apps: the same Kotlin code, compiled by Kotlin/Native.
 *
 *   void colorhurry_ble_open(void (*on_data)(const uint8_t *, int32_t), void (*on_state)(int32_t));
 *   int32_t colorhurry_ble_state(void);
 *   void colorhurry_ble_scan(int32_t on);
 *   void colorhurry_ble_close(void);
 *
 * State codes are the ordinals of BluetoothState. Callbacks come on a dispatch
 * queue of the library, not on the caller's thread.
 */

public typealias DataCallback = CPointer<CFunction<(CPointer<ByteVar>?, Int) -> Unit>>
public typealias StateCallback = CPointer<CFunction<(Int) -> Unit>>

private var scanner: CoreBluetoothScanner? = null

@HiddenFromObjC
@CName("colorhurry_ble_open")
public fun bleOpen(dataCallback: DataCallback, stateCallback: StateCallback) {
    scanner?.stopScan()
    scanner = CoreBluetoothScanner(
        listener = object : ScanListener {
            override fun onManufacturerData(data: ByteArray) {
                if (data.isEmpty()) return
                data.usePinned { dataCallback(it.addressOf(0), data.size) }
            }

            override fun onState(state: BluetoothState) {
                stateCallback(state.ordinal)
            }
        },
        queue = dispatch_queue_create("com.colorhurry.ble", null),
    )
}

@HiddenFromObjC
@CName("colorhurry_ble_state")
public fun bleState(): Int = (scanner?.state ?: BluetoothState.Unknown).ordinal

@HiddenFromObjC
@CName("colorhurry_ble_scan")
public fun bleScan(on: Int) {
    if (on != 0) scanner?.startScan() else scanner?.stopScan()
}

@HiddenFromObjC
@CName("colorhurry_ble_close")
public fun bleClose() {
    scanner?.stopScan()
    scanner = null
}
