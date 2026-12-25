package com.k450.remote

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

data class PairedDevice(val name: String, val address: String)

/** Client SPP. L'appelant garantit la permission BLUETOOTH_CONNECT. */
@SuppressLint("MissingPermission")
class BtClient(
    context: Context,
    private val scope: CoroutineScope,
    private val onEvent: (BtEvent) -> Unit,
    private val onClosed: () -> Unit,
) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val writeLock = Mutex()

    @Volatile
    private var socket: BluetoothSocket? = null

    fun isEnabled() = adapter?.isEnabled == true

    fun pairedDevices(): List<PairedDevice> = adapter?.bondedDevices.orEmpty()
        .map { PairedDevice(it.name ?: it.address, it.address) }
        .sortedByDescending { it.looksLikeSoundbar() }

    suspend fun connect(address: String) = withContext(Dispatchers.IO) {
        close()
        val device = checkNotNull(adapter).getRemoteDevice(address)
        val s = open(device)
        socket = s
        scope.launch(Dispatchers.IO) { read(s) }
        Unit
    }

    /** Même ordre d'essai que l'app Samsung : service SPP, puis canaux RFCOMM 1 et 2. */
    private fun open(device: BluetoothDevice): BluetoothSocket {
        val attempts = listOf<() -> BluetoothSocket>(
            { device.createInsecureRfcommSocketToServiceRecord(SPP) },
            { channel(device, 1) },
            { channel(device, 2) },
        )
        var last: Exception? = null
        for (create in attempts) {
            var s: BluetoothSocket? = null
            try {
                s = create()
                s.connect()
                return s
            } catch (e: IOException) {
                last = e
            } catch (e: ReflectiveOperationException) {
                last = e
            }
            runCatching { s?.close() }
        }
        throw IOException("Connexion impossible", last)
    }

    private fun channel(device: BluetoothDevice, n: Int) = device.javaClass
        .getMethod("createInsecureRfcommSocket", Int::class.javaPrimitiveType)
        .invoke(device, n) as BluetoothSocket

    private fun read(s: BluetoothSocket) {
        val parser = BtParser()
        val buffer = ByteArray(512)
        try {
            while (true) {
                val n = s.inputStream.read(buffer)
                if (n < 0) break
                parser.feed(buffer, n).forEach(onEvent)
            }
        } catch (_: IOException) {
            // Fermeture du lien : traitée ci-dessous.
        }
        if (socket === s) {
            close()
            onClosed()
        }
    }

    suspend fun send(vararg commands: ByteArray): Boolean = withContext(Dispatchers.IO) {
        writeLock.withLock {
            val s = socket ?: return@withLock false
            try {
                commands.forEach { s.outputStream.write(it) }
                true
            } catch (_: IOException) {
                false
            }
        }
    }

    fun close() {
        val s = socket
        socket = null
        runCatching { s?.close() }
    }

    private companion object {
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}

fun PairedDevice.looksLikeSoundbar() = name.contains("soundbar", ignoreCase = true)
