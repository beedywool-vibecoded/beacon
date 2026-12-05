package casa.mignon.beacon.lights

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The LED strip over Bluetooth, from a lights step: connect, send the frames, disconnect, all within
 * about 8 s, with no service and nothing left connected (lights/docs/ble-protocol.md: MTU 63, a short
 * pause, one read of fff3 before the first write, status 133 retried twice 1.2 s apart). Blocking:
 * call it from the engine's thread, never the main one.
 */
@SuppressLint("MissingPermission")
object BleLight {
    class LightException(message: String) : Exception(message)

    private sealed class Ev {
        data class State(val status: Int, val connected: Boolean) : Ev()
        object Mtu : Ev()
        data class Services(val status: Int) : Ev()
        object Read : Ev()
        data class Wrote(val status: Int) : Ev()
    }

    fun allowed(c: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun send(c: Context, address: String, name: String, frames: List<ByteArray>, timeoutMs: Long = 8000) {
        if (!allowed(c)) throw SecurityException("Bluetooth not allowed")
        val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter ?: throw LightException("No Bluetooth")
        if (!adapter.isEnabled) throw LightException("Bluetooth is off")
        val device = try { adapter.getRemoteDevice(address) } catch (e: IllegalArgumentException) { throw LightException("Pick the strip again") }
        val deadline = System.currentTimeMillis() + timeoutMs
        var last: Exception = LightException("The strip did not answer")
        for (attempt in 0 until 3) {
            if (attempt > 0) {
                if (System.currentTimeMillis() + 1200 > deadline) break
                Thread.sleep(1200)
            }
            try {
                return once(c, device, name, frames, deadline)
            } catch (e: Retry) {
                last = LightException("The strip did not answer")
            }
        }
        throw last
    }

    private class Retry : Exception()

    private fun once(c: Context, device: BluetoothDevice, name: String, frames: List<ByteArray>, deadline: Long) {
        val q = LinkedBlockingQueue<Ev>()
        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                q.put(Ev.State(status, newState == BluetoothProfile.STATE_CONNECTED))
            }
            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) { q.put(Ev.Mtu) }
            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { q.put(Ev.Services(status)) }
            @Deprecated("API < 33")
            override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) { q.put(Ev.Read) }
            override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray, status: Int) { q.put(Ev.Read) }
            override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, status: Int) { q.put(Ev.Wrote(status)) }
        }
        fun next(): Ev? = q.poll((deadline - System.currentTimeMillis()).coerceAtLeast(1), TimeUnit.MILLISECONDS)
        val gatt = device.connectGatt(c, false, cb, BluetoothDevice.TRANSPORT_LE) ?: throw Retry()
        try {
            when (val e = next()) {
                is Ev.State -> if (!e.connected) throw if (e.status == 133) Retry() else LightException("The strip did not answer")
                null -> throw LightException("The strip is out of reach")
                else -> {}
            }
            // MTU first (the controller drops a write sent too early), then the pause it needs
            if (gatt.requestMtu(63)) q.poll(1500, TimeUnit.MILLISECONDS)
            Thread.sleep(500)
            gatt.discoverServices()
            val sv = generateSequence { next() }.firstOrNull { it is Ev.Services || (it is Ev.State && !it.connected) }
            if (sv !is Ev.Services) throw LightException("The strip went away")
            val ch = gatt.getService(UUID.fromString(Elk.SERVICE))?.getCharacteristic(UUID.fromString(Elk.CHARACTERISTIC))
                ?: throw LightException("This is not a light strip")
            if (gatt.readCharacteristic(ch)) q.poll(1000, TimeUnit.MILLISECONDS)
            val noResponse = ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0
            val type = if (noResponse) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            val encrypted = Elk.isEncryptedName(name)
            for ((i, f) in frames.withIndex()) {
                val bytes = Elk.forDevice(f, encrypted)
                write(gatt, ch, bytes, type)
                // A write without response is only queued: give each its moment (Lights waits too)
                if (!noResponse) q.poll(1000, TimeUnit.MILLISECONDS)
                // After "power on", the strip's wake-up time before the look (Elk.pauseAfter)
                if (i < frames.lastIndex) Elk.pauseAfter(f, noResponse).takeIf { it > 0 }?.let(Thread::sleep)
            }
            Thread.sleep(150)
        } finally {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }

    @Suppress("DEPRECATION")
    private fun write(g: BluetoothGatt, ch: BluetoothGattCharacteristic, bytes: ByteArray, type: Int) {
        if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(ch, bytes, type)
        } else {
            ch.writeType = type
            ch.value = bytes
            g.writeCharacteristic(ch)
        }
    }

    data class Found(val address: String, val name: String, val rssi: Int)

    fun scanAllowed(c: Context): Boolean = if (Build.VERSION.SDK_INT >= 31) {
        c.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    } else {
        c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    /** Looks for strips for `ms` (read only: nothing connects), strips first, then other named devices. */
    fun scan(c: Context, ms: Long, done: (List<Found>?, String?) -> Unit) {
        if (!scanAllowed(c)) return done(null, "Allow Nearby devices first.")
        val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter ?: return done(null, "This phone has no Bluetooth.")
        if (!adapter.isEnabled) return done(null, "Turn Bluetooth on first.")
        val scanner = adapter.bluetoothLeScanner ?: return done(null, "Turn Bluetooth on first.")
        val found = linkedMapOf<String, Found>()
        val cb = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                val name = r.scanRecord?.deviceName ?: runCatching { r.device.name }.getOrNull() ?: return
                synchronized(found) { found[r.device.address] = Found(r.device.address, name, r.rssi) }
            }
        }
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching { scanner.stopScan(cb) }
            val list = synchronized(found) { found.values.toList() }
            done(list.sortedWith(compareByDescending<Found> { f -> Elk.NAME_PREFIXES.any { f.name.uppercase().startsWith(it) } }.thenByDescending { it.rssi }), null)
        }, ms)
    }
}
