package com.vypyr.miditest.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import java.util.Locale

class VypyrMidiManager(context: Context) {

    enum class LogType { TX, RX, INFO, ERROR }

    interface Listener {
        fun onConnectionChanged(connected: Boolean, deviceName: String) {}
        fun onMidiLog(type: LogType, message: String) {}
        fun onMidiReceived(bytes: ByteArray) {}
    }

    private val midiManager: MidiManager? =
        context.getSystemService(Context.MIDI_SERVICE) as? MidiManager

    private var midiDevice: MidiDevice? = null
    private var inputPort: MidiInputPort? = null   // App -> Amp
    private var outputPort: MidiOutputPort? = null // Amp -> App

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<Listener>()

    var isConnected: Boolean = false
        private set
    var connectedDeviceName: String = "Disconnected"
        private set

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            emitLog(LogType.INFO, "MIDI device attached: ${getDeviceName(device)}")
            if (!isConnected) {
                scanAndConnect()
            }
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            emitLog(LogType.INFO, "MIDI device detached: ${getDeviceName(device)}")
            if (midiDevice?.info?.id == device.id) {
                close()
                notifyConnection(false, "Disconnected — Enable OTG")
            }
        }
    }

    private val incomingReceiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            val copy = msg.copyOfRange(offset, offset + count)
            val hex = VypyrMidiProtocol.toHex(copy)
            mainHandler.post {
                emitLog(LogType.RX, hex)
                listeners.forEach { it.onMidiReceived(copy) }
            }
        }
    }

    fun addListener(listener: Listener) {
        listeners.add(listener)
        listener.onConnectionChanged(isConnected, connectedDeviceName)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    @Suppress("DEPRECATION")
    fun start() {
        if (midiManager == null) {
            notifyConnection(false, "MIDI API unavailable")
            emitLog(LogType.ERROR, "Android MidiManager service not found")
            return
        }
        midiManager.registerDeviceCallback(deviceCallback, mainHandler)
        scanAndConnect()
    }

    fun stop() {
        midiManager?.unregisterDeviceCallback(deviceCallback)
        close()
    }

    @Suppress("DEPRECATION")
    fun scanAndConnect() {
        val manager = midiManager ?: return
        close()

        val devices = manager.devices
        emitLog(LogType.INFO, "Scanning MIDI ports (${devices.size} found)")
        if (devices.isEmpty()) {
            notifyConnection(false, "No MIDI amp found — Enable OTG")
            return
        }

        devices.forEach { info ->
            emitLog(
                LogType.INFO,
                "• ${getDeviceName(info)} [in=${info.inputPortCount}, out=${info.outputPortCount}]"
            )
        }

        val target = devices.firstOrNull { info ->
            val name = getDeviceName(info).lowercase(Locale.ROOT)
            (name.contains("vypyr") || name.contains("peavey")) && info.inputPortCount > 0
        } ?: devices.firstOrNull { it.inputPortCount > 0 }

        if (target == null) {
            notifyConnection(false, "No writable MIDI port")
            return
        }

        val name = getDeviceName(target)
        notifyConnection(false, "Connecting to $name...")

        manager.openDevice(target, { device ->
            if (device == null) {
                emitLog(LogType.ERROR, "Failed to open $name")
                notifyConnection(false, "Failed to open $name")
                return@openDevice
            }

            midiDevice = device
            if (target.inputPortCount > 0) {
                inputPort = device.openInputPort(0)
            }
            if (target.outputPortCount > 0) {
                outputPort = device.openOutputPort(0)
                outputPort?.connect(incomingReceiver)
            }

            if (inputPort != null) {
                emitLog(LogType.INFO, "Connected to $name")
                notifyConnection(true, name)
            } else {
                emitLog(LogType.ERROR, "Input port could not be opened")
                notifyConnection(false, "Port error")
            }
        }, mainHandler)
    }

    fun send(bytes: ByteArray, description: String? = null): Boolean {
        val port = inputPort
        if (port == null) {
            emitLog(LogType.ERROR, "Not connected (tried: ${description ?: VypyrMidiProtocol.toHex(bytes)})")
            return false
        }
        return try {
            port.send(bytes, 0, bytes.size)
            val hex = VypyrMidiProtocol.toHex(bytes)
            val label = if (description != null) "$hex  ($description)" else hex
            emitLog(LogType.TX, label)
            true
        } catch (e: Exception) {
            emitLog(LogType.ERROR, "Send failed: ${e.message}")
            false
        }
    }

    private fun close() {
        try {
            outputPort?.disconnect(incomingReceiver)
            outputPort?.close()
            inputPort?.close()
            midiDevice?.close()
        } catch (_: Exception) {
        }
        outputPort = null
        inputPort = null
        midiDevice = null
    }

    private fun notifyConnection(connected: Boolean, name: String) {
        isConnected = connected
        connectedDeviceName = name
        mainHandler.post {
            listeners.forEach { it.onConnectionChanged(connected, name) }
        }
    }

    private fun emitLog(type: LogType, message: String) {
        mainHandler.post {
            listeners.forEach { it.onMidiLog(type, message) }
        }
    }

    private fun getDeviceName(info: MidiDeviceInfo): String {
        val props = info.properties
        return props.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: props.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
            ?: "MIDI Device #${info.id}"
    }
}
