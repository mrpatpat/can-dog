package com.mrpatpat.can_dog

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ActivityNotFoundException
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class CanSnifferController(context: Context) : SerialInputOutputManager.Listener {
    private val launchContext = context
    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as UsbManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val parser = SlcanParser()
    private val logLock = Any()
    private val logFile = createLogFile()
    private var logStartTimestampMillis: Long? = null

    private var port: UsbSerialPort? = null
    private var ioManager: SerialInputOutputManager? = null
    private var pendingDevice: UsbSerialDevice? = null

    val devices = mutableStateListOf<UsbSerialDevice>()
    val frames = mutableStateListOf<CanFrame>()
    val aggregateFrames = mutableStateListOf<AggregateCanFrame>()

    var selectedDevice by mutableStateOf<UsbSerialDevice?>(null)
        private set
    var selectedBitrate by mutableStateOf(CanBitrate.Kbps500)
        private set
    var statusText by mutableStateOf("No device selected")
        private set
    var isConnected by mutableStateOf(false)
        private set
    var logFrameCount by mutableStateOf(0)
        private set

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_USB_PERMISSION) return

            val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            val match = pendingDevice?.takeIf { pending ->
                device != null && pending.hasSameUsbIdentity(device)
            }?.let(::currentSerialDeviceFor)
            pendingDevice = null

            if (granted && match != null) {
                openDevice(match)
            } else {
                statusText = "USB permission denied"
            }
        }
    }

    init {
        ContextCompat.registerReceiver(
            appContext,
            permissionReceiver,
            IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refreshDevices()
    }

    fun refreshDevices() {
        val found = usbManager.deviceList.values.flatMap { usbDevice ->
            val driver = serialDriverFor(usbDevice)
            if (driver == null) {
                listOf(
                    UsbSerialDevice(
                        device = usbDevice,
                        portIndex = 0,
                        isSerial = false,
                        note = "USB device visible, not SLCAN serial",
                    ),
                )
            } else {
                driver.ports.mapIndexed { portIndex, _ ->
                    UsbSerialDevice(
                        device = driver.device,
                        portIndex = portIndex,
                        isSerial = true,
                        note = "USB serial",
                    )
                }
            }
        }.sortedWith(compareBy<UsbSerialDevice> { !it.isSerial }.thenBy { it.displayName })

        devices.clear()
        devices.addAll(found)

        selectedDevice = selectedDevice?.let { selected ->
            found.firstOrNull { it.hasSameUsbIdentity(selected.device) && it.portIndex == selected.portIndex }
        } ?: found.firstOrNull { it.isSerial } ?: found.firstOrNull()

        if (!isConnected) {
            val serialCount = found.count { it.isSerial }
            statusText = when {
                found.isEmpty() -> "No USB devices found"
                serialCount == 0 -> "USB device found, but no SLCAN serial interface"
                else -> "Ready: $serialCount serial device${if (serialCount == 1) "" else "s"}"
            }
        }
    }

    fun selectDevice(device: UsbSerialDevice) {
        if (!isConnected) {
            selectedDevice = device
        }
    }

    fun selectBitrate(bitrate: CanBitrate) {
        if (!isConnected) {
            selectedBitrate = bitrate
        }
    }

    fun connect() {
        val device = selectedDevice ?: run {
            statusText = "Select a USB serial device first"
            return
        }
        if (!device.isSerial) {
            statusText = "Selected USB device is not SLCAN serial"
            return
        }

        val currentDevice = currentSerialDeviceFor(device) ?: run {
            refreshDevices()
            statusText = "USB device disappeared; refresh or replug the adapter"
            return
        }

        if (usbManager.hasPermission(currentDevice.device)) {
            openDevice(currentDevice)
            return
        }

        pendingDevice = currentDevice
        statusText = "Waiting for USB permission"
        usbManager.requestPermission(currentDevice.device, permissionIntent())
    }

    fun disconnect() {
        executor.execute {
            closePort()
            mainHandler.post {
                isConnected = false
                statusText = "Disconnected"
            }
        }
    }

    fun clearFrames() {
        frames.clear()
        aggregateFrames.clear()
    }

    fun shareLogByEmail() {
        if (logFrameCount == 0) {
            statusText = "No logged frames to share"
            return
        }

        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            logFile,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "can-dog CAN log")
            putExtra(Intent.EXTRA_TEXT, "CAN log attached.")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Send CAN log")

        try {
            launchContext.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            statusText = "No app available to send the log"
        }
    }

    fun shareScopeSettingsByEmail(scopeSettingsText: String) {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            logFile,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "can-dog scope settings")
            putExtra(Intent.EXTRA_TEXT, scopeSettingsText)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Email scope settings")

        try {
            launchContext.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            statusText = "No app available to send scope settings"
        }
    }

    fun dispose() {
        closePort()
        runCatching { appContext.unregisterReceiver(permissionReceiver) }
        executor.shutdownNow()
    }

    override fun onNewData(data: ByteArray) {
        val parsed = parser.append(data)
        if (parsed.isEmpty()) return

        appendLog(parsed)
        mainHandler.post {
            frames.addAll(parsed)
            updateAggregateFrames(parsed)
            logFrameCount += parsed.size
            val overflow = frames.size - MAX_FRAMES
            if (overflow > 0) {
                repeat(overflow) { frames.removeAt(0) }
            }
        }
    }

    override fun onRunError(e: Exception) {
        mainHandler.post {
            isConnected = false
            statusText = "Serial read failed: ${e.message ?: e.javaClass.simpleName}"
        }
        closePort()
    }

    private fun openDevice(device: UsbSerialDevice) {
        statusText = "Connecting"
        executor.execute {
            try {
                closePort()
                val currentDevice = currentSerialDeviceFor(device)
                    ?: throw IOException("USB device disconnected or no longer visible")
                val driver = serialDriverFor(currentDevice.device)
                    ?: throw IOException("No serial driver for USB device")
                val selectedPort = driver.ports.getOrNull(currentDevice.portIndex)
                    ?: throw IOException("Serial port ${currentDevice.portIndex} unavailable")
                val connection = try {
                    usbManager.openDevice(driver.device)
                } catch (e: IllegalArgumentException) {
                    throw IOException("Android blocked or lost this USB device; replug and tap Refresh", e)
                } catch (e: SecurityException) {
                    throw IOException("USB permission was not granted", e)
                } ?: throw IOException("Unable to open USB device")

                selectedPort.open(connection)
                selectedPort.setParameters(
                    SERIAL_BAUD_RATE,
                    UsbSerialPort.DATABITS_8,
                    UsbSerialPort.STOPBITS_1,
                    UsbSerialPort.PARITY_NONE,
                )
                selectedPort.write(
                    "C\r${selectedBitrate.slcanCommand}\rO\r".toByteArray(Charsets.US_ASCII),
                    WRITE_TIMEOUT_MS,
                )

                val manager = SerialInputOutputManager(selectedPort, this)
                port = selectedPort
                ioManager = manager
                manager.start()

                mainHandler.post {
                    isConnected = true
                    statusText = "Connected at ${selectedBitrate.label}"
                }
            } catch (e: Exception) {
                closePort()
                mainHandler.post {
                    isConnected = false
                    refreshDevices()
                    statusText = "Connect failed: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
    }

    private fun closePort() {
        runCatching { port?.write("C\r".toByteArray(Charsets.US_ASCII), WRITE_TIMEOUT_MS) }
        ioManager?.stop()
        ioManager = null
        runCatching { port?.close() }
        port = null
    }

    private fun serialDriverFor(device: UsbDevice) =
        UsbSerialProber.getDefaultProber().probeDevice(device)
            ?: if (looksLikeCdcAcm(device)) CdcAcmSerialDriver(device) else null

    private fun currentSerialDeviceFor(selected: UsbSerialDevice): UsbSerialDevice? {
        val currentUsbDevice = usbManager.deviceList.values.firstOrNull(selected::hasSameUsbIdentity)
            ?: return null
        val driver = serialDriverFor(currentUsbDevice) ?: return null
        if (selected.portIndex !in driver.ports.indices) return null

        return UsbSerialDevice(
            device = driver.device,
            portIndex = selected.portIndex,
            isSerial = true,
            note = "USB serial",
        )
    }

    private fun looksLikeCdcAcm(device: UsbDevice): Boolean {
        if (CdcAcmSerialDriver.probe(device)) return true

        for (index in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(index)
            if (
                usbInterface.interfaceClass == UsbConstants.USB_CLASS_COMM ||
                usbInterface.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
            ) {
                return true
            }
        }

        return false
    }

    private fun updateAggregateFrames(newFrames: List<CanFrame>) {
        newFrames.forEach { frame ->
            val index = aggregateFrames.indexOfFirst { it.matches(frame) }
            if (index < 0) {
                aggregateFrames.add(AggregateCanFrame.from(frame))
            } else {
                aggregateFrames[index] = aggregateFrames[index].updated(frame)
            }
        }
        aggregateFrames.sortWith(
            compareBy<AggregateCanFrame> { !it.latestFrame.isExtended }
                .thenBy { it.latestFrame.id },
        )
    }

    private fun permissionIntent(): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(appContext, 0, Intent(ACTION_USB_PERMISSION), flags)
    }

    private fun createLogFile(): File {
        val directory = File(appContext.filesDir, "can_logs")
        directory.mkdirs()
        val name = "candog-${LOG_FILE_STAMP.format(Date())}.log"
        val file = File(directory, name)
        file.writeText(
            "# can-dog SLCAN classic CAN log\n" +
                "# created=${LOG_TIME_STAMP.format(Date())}\n" +
                "# fields=timestamp_ms,delta_s,type,id,dlc,data,raw\n",
            Charsets.UTF_8,
        )
        return file
    }

    private fun appendLog(frames: List<CanFrame>) {
        val text = buildString {
            frames.forEach { frame ->
                val first = synchronized(logLock) {
                    logStartTimestampMillis ?: frame.timestampMillis.also {
                        logStartTimestampMillis = it
                    }
                }
                val type = when {
                    frame.isRemote && frame.isExtended -> "extended_remote"
                    frame.isRemote -> "standard_remote"
                    frame.isExtended -> "extended_data"
                    else -> "standard_data"
                }
                append(frame.timestampMillis)
                append(',')
                append("%.6f".format(Locale.US, (frame.timestampMillis - first) / 1000.0))
                append(',')
                append(type)
                append(',')
                append(frame.idText)
                append(',')
                append(frame.dlc)
                append(',')
                append(frame.dataText)
                append(',')
                append(frame.rawLine)
                append('\n')
            }
        }
        synchronized(logLock) {
            logFile.appendText(text, Charsets.UTF_8)
        }
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.mrpatpat.can_dog.USB_PERMISSION"
        private const val SERIAL_BAUD_RATE = 115200
        private const val WRITE_TIMEOUT_MS = 1000
        private const val MAX_FRAMES = 1000
        private val LOG_FILE_STAMP = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        private val LOG_TIME_STAMP = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US)
    }
}

data class AggregateCanFrame(
    val latestFrame: CanFrame,
    val firstTimestampMillis: Long,
    val previousTimestampMillis: Long?,
    val count: Long,
) {
    fun matches(frame: CanFrame): Boolean =
        latestFrame.id == frame.id &&
            latestFrame.isExtended == frame.isExtended &&
            latestFrame.isRemote == frame.isRemote

    fun updated(frame: CanFrame): AggregateCanFrame =
        copy(
            latestFrame = frame,
            previousTimestampMillis = latestFrame.timestampMillis,
            count = count + 1,
        )

    val periodMillis: Long?
        get() = previousTimestampMillis?.let { latestFrame.timestampMillis - it }

    companion object {
        fun from(frame: CanFrame) = AggregateCanFrame(
            latestFrame = frame,
            firstTimestampMillis = frame.timestampMillis,
            previousTimestampMillis = null,
            count = 1,
        )
    }
}

enum class CanBitrate(
    val label: String,
    val slcanCommand: String,
) {
    Kbps10("10 kbit/s", "S0"),
    Kbps20("20 kbit/s", "S1"),
    Kbps50("50 kbit/s", "S2"),
    Kbps100("100 kbit/s", "S3"),
    Kbps125("125 kbit/s", "S4"),
    Kbps250("250 kbit/s", "S5"),
    Kbps500("500 kbit/s", "S6"),
    Kbps800("800 kbit/s", "S7"),
    Mbps1("1 Mbit/s", "S8"),
}

data class UsbSerialDevice(
    val device: UsbDevice,
    val portIndex: Int,
    val isSerial: Boolean,
    val note: String,
) {
    val displayName: String
        get() = buildString {
            append(device.productName ?: device.deviceName)
            append("  ")
            append(device.vendorId.toString(16).uppercase().padStart(4, '0'))
            append(":")
            append(device.productId.toString(16).uppercase().padStart(4, '0'))
            if (portIndex != 0) {
                append(" port ")
                append(portIndex)
            }
            append(" - ")
            append(note)
        }

    val usbIdText: String
        get() = buildString {
            append("class ")
            append(device.deviceClass)
            append(", subclass ")
            append(device.deviceSubclass)
            append(", protocol ")
            append(device.deviceProtocol)
        }

    fun hasSameUsbIdentity(other: UsbDevice): Boolean =
        device.vendorId == other.vendorId &&
            device.productId == other.productId &&
            device.deviceClass == other.deviceClass &&
            device.deviceSubclass == other.deviceSubclass &&
            device.deviceProtocol == other.deviceProtocol
}
