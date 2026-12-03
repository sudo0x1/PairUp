package com.sudo.bluetoothchat

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import com.sudo.bluetoothchat.data.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

@HiltViewModel
class BluetoothViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager.adapter

    private val _boundDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val boundDevices: StateFlow<List<BluetoothDevice>> = _boundDevices.asStateFlow()

    private val _scanDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val scanDevices: StateFlow<List<BluetoothDevice>> = _scanDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()


    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    private val _connectionState = MutableStateFlow<BTConnectionState>(BTConnectionState.Disconnected)
    val connectionState: StateFlow<BTConnectionState> = _connectionState.asStateFlow()


    private var mmServerSocket: BluetoothServerSocket? = null
    private var clientSocket: BluetoothSocket? = null
    private var acceptJob: Job? = null
    private var connectJob: Job? = null
    private var receiverRegistered: Boolean = false
    private var initialized = false
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }  ?: return
                    try {
                        device?.let { currentDevice ->
                            _scanDevices.update { devices ->
                                if (devices.any { it.address == currentDevice.address }) devices
                                else devices + currentDevice
                            }
                        }
                    }catch (e: Exception){
                        Log.e("BT", "ACTION_FOUND: missing BLUETOOTH_CONNECT", e)
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _scanDevices.value = emptyList()
                    _isScanning.update { true }
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.update { false }
                }

                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                    if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
                        _isScanning.value = false
                        _scanDevices.value = emptyList()
                    }
                }
            }
        }
    }


    private var connectedInput: InputStream? = null
    private var connectedOutput: OutputStream? = null
    private var readJob: Job? = null
    @Volatile private var socketActive = false

    // ============================================================================================
    // Bluetooth Device Management & Discovery
    // ============================================================================================

    /**
     * Initializes the Bluetooth workflow by fetching paired devices and registering for broadcasts.
     */
    fun onBluetoothInitilized() {
        Log.d("BT", "onBluetoothInitilized, initialized=$initialized")
        if (initialized) return
        initialized = true
        queryPairedDevices()
        registerBroadcast()
         startServerSocket()
    }

    /**
     * Fetches the list of devices already bonded (paired) with this phone.
     */
    private fun queryPairedDevices() {
        val pairedDevices = bluetoothAdapter?.bondedDevices
        _boundDevices.update {
            pairedDevices?.toList().orEmpty()
        }
    }

    /**
     * Registers a BroadcastReceiver to listen for discovered devices and BT state changes.
     */
    private fun registerBroadcast() {
        Log.d("BT", "registerBroadcast, alreadyRegistered=$receiverRegistered")
        if(receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        Log.d("BT", "receiver registered")
        receiverRegistered = true
    }

    /**
     * Starts scanning for nearby Bluetooth devices.
     * Note: This is a resource-intensive process.
     */
    fun startRemoteDeviceDiscovery() {
        println("DEBUG => startDiscovery")
        val adapter = bluetoothAdapter ?: return
        println("DEBUG => adapter")
        if (_isScanning.value) {
            println("DEBUG => still scanning")
            return
        }
        if (!adapter.startDiscovery()) {
            _isScanning.value = false
            println("DEBUG => stopped discovering")
            return
        }
        println("DEBUG => scanning")
        _isScanning.value = true
        queryPairedDevices()
    }

    /**
     * Stops the ongoing device discovery process.
     */
    fun stopDiscovery() {
        bluetoothAdapter?.cancelDiscovery()
        _isScanning.value = false
    }

    // ============================================================================================
    // Bluetooth Connection & Communication
    // ============================================================================================

    /**
     * Opens a server socket and starts listening for incoming connection requests.
     */
    private fun startServerSocket() {
        if (acceptJob?.isActive == true) return
        acceptJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val ss = bluetoothAdapter?.listenUsingRfcommWithServiceRecord(SERVICE_NAME, MY_UUID)
                    ?: return@launch
                mmServerSocket = ss
                if (_connectionState.value is BTConnectionState.Disconnected) {
                    _connectionState.value = BTConnectionState.Listening
                }
                val socket = try { ss.accept() } catch (e: IOException) {
                    Log.d("BT", "accept ended: ${e.message}")
                    null
                }
                try { ss.close() } catch (_: IOException) {}
                mmServerSocket = null
                if (socket != null) {
                    manageMyConnectedSocket(socket)
                }
            } catch (e: SecurityException) {
                Log.e("BT", "server socket permission error", e)
            }
        }
    }

    /**
     * Closes the server socket and stops the listening job.
     */
    private fun stopServerSocket() {
        try {
            mmServerSocket?.close()
        } catch (e: IOException) {
            Log.e("DEBUG", "Could not close server socket", e)
        }
        if (_connectionState.value is BTConnectionState.Listening) {
            _connectionState.value = BTConnectionState.Disconnected
        }
        mmServerSocket = null
        acceptJob?.cancel()
        acceptJob = null
    }

    /**
     * Initiates a connection to a remote device as a client.
     */
    fun connectToServerSocket(device: BluetoothDevice) {
        if (connectJob?.isActive == true) return
        if (_connectionState.value is BTConnectionState.Connected) return
        connectJob = viewModelScope.launch {
            try {
                _connectionState.value = BTConnectionState.Connecting
                bluetoothAdapter?.cancelDiscovery()
                val s = withContext(Dispatchers.IO) {
                    device.createRfcommSocketToServiceRecord(MY_UUID)
                }
                withContext(Dispatchers.IO) { s.connect() }
                Log.d("BT", "client connected")
                manageMyConnectedSocket(s)
            } catch (e: Exception) {
                Log.e("BT", "Connection failed", e)
                stopClientSocket()
                _connectionState.value = BTConnectionState.Disconnected
                startServerSocket()   // re-arm
            }
        }
    }

    /**
     * Configures the data streams for an established socket and starts the read loop.
     */
    private fun manageMyConnectedSocket(socket: BluetoothSocket) {
        println("DEBUG_1 ${socket.isConnected}")
        clientSocket = socket
        socketActive = true
        connectedInput = socket.inputStream
        connectedOutput = socket.outputStream
        val deviceName = try {
            socket.remoteDevice.name ?: socket.remoteDevice.address
        }catch (_: SecurityException){"?"}

        _connectionState.value = BTConnectionState.Connected(deviceName)
        readJob = viewModelScope.launch() {
            readLooop()
        }

    }

    /**
     * Continuous loop that reads data from the input stream and updates the message list.
     */
    private suspend fun readLooop() {
        val input = connectedInput ?: return
        val buffer = ByteArray(1024)
        val sb = StringBuilder()

        try {
            while (socketActive) {
                val numBytes = withContext(Dispatchers.IO) { input.read(buffer) }
                if (numBytes < 0) {
                    Log.i("BT", "peer closed stream")
                    break
                }
                sb.append(String(buffer, 0, numBytes))

                var idx: Int
                while (sb.indexOf("\n").also { idx = it } >= 0) {
                    val line = sb.substring(0, idx)
                    sb.delete(0, idx + 1)
                    if (line.isNotEmpty()) {
                        _messages.update { it + Message(line, isOutgoing = false) }
                    }
                }
            }
        } catch (e: IOException) {
            Log.d("BT", "read loop ended: ${e.message}")
        }

        onPeerDisconnected()   // ← only AFTER loop exits
    }

    /**
     * Sends a string of text to the connected peer.
     */
    fun sendMessage(text: String) {
        if (text.isBlank()) return
        if (_connectionState.value !is BTConnectionState.Connected) {
            Log.w("BT", "sendMessage: not connected")
            return
        }
        val out = connectedOutput ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                out.write((text + "\n").toByteArray())
                out.flush()
                _messages.update { it + Message(text, isOutgoing = true) }
            } catch (e: IOException) {
                Log.e("BT", "write failed", e)
                onPeerDisconnected()
            }
        }
    }

    /**
     * Public method to manually terminate the current connection.
     */
    fun disconnect() {
        onPeerDisconnected()
    }

    /**
     * Internal cleanup when a peer disconnects or a connection is lost.
     */
    private fun onPeerDisconnected() {
        Log.d("BT", "peer disconnected")
        stopClientSocket()
        _connectionState.value = BTConnectionState.Disconnected
        startServerSocket()
    }

    /**
     * Closes client-side socket resources and cancels associated jobs.
     */
    private fun stopClientSocket() {
        socketActive = false
        readJob?.cancel(); readJob = null
        try { connectedInput?.close() } catch (_: IOException) {}
        try { connectedOutput?.close() } catch (_: IOException) {}
        try { clientSocket?.close() } catch (_: IOException) {}
        connectedInput = null
        connectedOutput = null
        clientSocket = null
        connectJob?.cancel()
        connectJob = null
    }


    /**
     * Cleans up resources, unregisters receivers, and stops discovery when
     * the ViewModel is destroyed.
     */
    override fun onCleared() {
        super.onCleared()
        try {
            context.unregisterReceiver(receiver)
            receiverRegistered = false
        }catch (e: Exception){
            receiverRegistered = false
        }
        bluetoothAdapter?.cancelDiscovery()
        stopServerSocket()
        stopClientSocket()
    }


    companion object {
        private val MY_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66")
        private const val SERVICE_NAME = "myserversocket"
    }
}