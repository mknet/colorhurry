package com.colorhurry.kmp.android

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.colorhurry.core.BleOp
import com.colorhurry.core.Color
import com.colorhurry.core.Protocol
import com.colorhurry.runtime.Radio
import com.colorhurry.runtime.RadioListener

/**
 * Scans and advertises Color Hurry manufacturer data. The payload comes from
 * the core's [Protocol]; this class only moves bytes. It keeps the fixes of
 * the Rust Android app: free a failed advertiser at once, retry codes 2 and 4
 * after 1 s up to 3 times while the core still wants the same color.
 */
@SuppressLint("MissingPermission")
class AndroidRadio(context: Context, private val listener: RadioListener) : Radio {
    override val canBroadcast: Boolean = true

    private val adapter = context.applicationContext.getSystemService(BluetoothManager::class.java)?.adapter
    private var scanner: BluetoothLeScanner? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var pickerChannel: Int? = null
    private var scanning = false
    private var wantedColor: Color? = null
    private var retries = 0
    private val handler = Handler(Looper.getMainLooper())

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val payload = result.scanRecord?.manufacturerSpecificData?.get(Protocol.COMPANY_ID) ?: return
            listener.onPayload(payload)
        }

        override fun onScanFailed(errorCode: Int) {
            listener.onStatus("Scan failed: $errorCode")
            scanning = false
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            retries = 0
        }

        override fun onStartFailure(errorCode: Int) {
            runCatching { advertiser?.stopAdvertising(this) }
            listener.onStatus("Advertise failed: ${describe(errorCode)}")
            val color = wantedColor ?: return
            val retryable = errorCode == ADVERTISE_FAILED_TOO_MANY_ADVERTISERS || errorCode == ADVERTISE_FAILED_INTERNAL_ERROR
            if (retryable && retries < MAX_RETRIES) {
                retries++
                handler.postDelayed({ if (wantedColor == color) startAdvertise(color) }, RETRY_DELAY_MS)
            }
        }
    }

    override fun apply(op: BleOp) {
        when (op) {
            BleOp.Off -> {
                close()
                listener.onStatus("BLE off")
            }
            is BleOp.Picker -> {
                pickerChannel = op.channel
                stopScan()
                listener.onStatus("Picker ch${op.channel}: tap Apply to broadcast")
            }
            is BleOp.Caller -> {
                pickerChannel = null
                cancelBroadcast()
                startScan()
                listener.onStatus("Caller ch${op.channel} scanning for ${op.color}…")
            }
            is BleOp.Broadcast -> {
                val color = op.color
                if (color == null) {
                    cancelBroadcast()
                    listener.onStatus(pickerChannel?.let { "Picker ch$it: selecting (not broadcasting)" } ?: "Broadcast cleared")
                } else {
                    handler.removeCallbacksAndMessages(null)
                    wantedColor = color
                    retries = 0
                    startAdvertise(color)
                }
            }
        }
    }

    private fun startScan() {
        val a = adapter
        if (a == null || !a.isEnabled) return listener.onStatus("Turn Bluetooth on")
        scanner = a.bluetoothLeScanner
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).setReportDelay(0).build()
        runCatching { scanner?.startScan(null, settings, scanCallback) }
            .onSuccess { scanning = true }
            .onFailure { listener.onStatus("Scan failed: ${it.message}") }
    }

    private fun startAdvertise(color: Color) {
        val payload = Protocol.encodeColor(pickerChannel ?: 0, color) ?: return
        val a = adapter
        if (a == null || !a.isEnabled) return listener.onStatus("Turn Bluetooth on")
        advertiser = a.bluetoothLeAdvertiser ?: return listener.onStatus("BLE advertising not supported on this device")
        stopAdvertise()
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(false)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder().setIncludeDeviceName(false).addManufacturerData(Protocol.COMPANY_ID, payload).build()
        runCatching { advertiser?.startAdvertising(settings, data, advertiseCallback) }
            .onFailure { listener.onStatus("Advertise failed: ${it.message}") }
        listener.onStatus("Broadcasting ch${pickerChannel ?: 0} $color")
    }

    private fun stopScan() {
        if (scanning) runCatching { scanner?.stopScan(scanCallback) }
        scanning = false
    }

    private fun stopAdvertise() {
        runCatching { advertiser?.stopAdvertising(advertiseCallback) }
    }

    private fun cancelBroadcast() {
        wantedColor = null
        retries = 0
        handler.removeCallbacksAndMessages(null)
        stopAdvertise()
    }

    override fun close() {
        stopScan()
        cancelBroadcast()
    }

    private companion object {
        const val MAX_RETRIES = 3
        const val RETRY_DELAY_MS = 1000L

        fun describe(code: Int): String = when (code) {
            AdvertiseCallback.ADVERTISE_FAILED_DATA_TOO_LARGE -> "payload too large ($code)"
            AdvertiseCallback.ADVERTISE_FAILED_TOO_MANY_ADVERTISERS ->
                "no free BLE advertiser ($code): close other Bluetooth apps or switch Bluetooth off and on"
            AdvertiseCallback.ADVERTISE_FAILED_ALREADY_STARTED -> "already started ($code)"
            AdvertiseCallback.ADVERTISE_FAILED_INTERNAL_ERROR -> "internal Bluetooth error ($code)"
            AdvertiseCallback.ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "advertising not supported ($code)"
            else -> "error $code"
        }
    }
}
