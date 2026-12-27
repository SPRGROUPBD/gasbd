package com.example.core

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

data class PairedPrinter(val name: String, val address: String)

object ThermalPrinterHelper {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    @SuppressLint("MissingPermission")
    fun listPairedPrinters(context: Context): List<PairedPrinter> {
        return try {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter? = manager?.adapter
            adapter?.bondedDevices?.map { device: BluetoothDevice ->
                PairedPrinter(name = device.name ?: "Thermal Printer", address = device.address)
            }.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printTextEscPos(context: Context, macAddress: String, receiptText: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(macAddress.isNotBlank()) { "Select a paired Bluetooth thermal printer in Settings" }
                val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                    ?: error("Bluetooth unavailable on this device")
                val adapter = manager.adapter ?: error("Bluetooth adapter not found")
                require(adapter.isEnabled) { "Turn on Bluetooth to print receipt" }
                val device = adapter.getRemoteDevice(macAddress)
                val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket.connect()
                socket.outputStream.use { out ->
                    out.write(byteArrayOf(0x1B, 0x40)) // ESC @ initialize
                    out.write(receiptText.toByteArray(Charsets.UTF_8))
                    out.write(byteArrayOf(0x1D, 0x56, 0x00)) // Cut paper if supported
                    out.flush()
                }
                socket.close()
            }
        }
}
