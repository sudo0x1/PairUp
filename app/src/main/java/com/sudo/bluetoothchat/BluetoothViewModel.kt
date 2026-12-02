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
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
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

    private val _isScanning = MutableStateFlow<Boolean>(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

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

    fun onBluetoothInitilized() {
        Log.d("BT", "onBluetoothInitilized, initialized=$initialized")
        if (initialized) return
        initialized = true
        queryPairedDevices()
        registerBroadcast()
//         startServerSocket()
    }

//    private fun startServerSocket() {
//        acceptJob?.cancel()
//        acceptJob = viewModelScope.launch(Dispatchers.IO) {
//            try {
//                mmServerSocket = bluetoothAdapter?.listenUsingRfcommWithServiceRecord(SERVICE_NAME, MY_UUID)
//                while (isActive) {
//                    val socket: BluetoothSocket? = mmServerSocket?.accept()
//                    socket?.also {
//                        // Handle connected socket here
//                        mmServerSocket?.close()
//                        break
//                    }
//                }
//            } catch (e: IOException) {
//                Log.e("DEBUG", "Socket's accept() method failed", e)
//            } finally {
//                stopServerSocket()
//            }
//        }
//    }
//
//    private fun stopServerSocket() {
//        try {
//            mmServerSocket?.close()
//        } catch (e: IOException) {
//            Log.e("DEBUG", "Could not close server socket", e)
//        }
//        mmServerSocket = null
//        acceptJob?.cancel()
//        acceptJob = null
//    }
//
//    fun connectToServerSocket(device: BluetoothDevice) {
//        connectJob?.cancel()
//        connectJob = viewModelScope.launch {
//            try {
//                // Stop server if running to avoid conflict
//                stopServerSocket()
//
//                clientSocket = withContext(Dispatchers.IO) {
//                    device.createRfcommSocketToServiceRecord(MY_UUID)
//                }
//
//                bluetoothAdapter?.cancelDiscovery()
//
//                withContext(Dispatchers.IO) {
//                    clientSocket?.connect()
//                }
//                // Handle successful connection
//                Log.d("DEBUG", "Connected to ${device.name}")
//            } catch (e: Exception) {
//                Log.e("DEBUG", "Connection failed", e)
//                stopClientSocket()
//            }
//        }
//    }
//
//    private fun stopClientSocket() {
//        try {
//            clientSocket?.close()
//        } catch (e: IOException) {
//            Log.e("DEBUG", "Could not close client socket", e)
//        }
//        clientSocket = null
//        connectJob?.cancel()
//        connectJob = null
//    }

    private fun queryPairedDevices() {
        val pairedDevices = bluetoothAdapter?.bondedDevices
        _boundDevices.update {
            pairedDevices?.toList().orEmpty()
        }
    }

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

    fun stopDiscovery() {
        bluetoothAdapter?.cancelDiscovery()
        _isScanning.value = false
    }

    override fun onCleared() {
        super.onCleared()
        try {
            context.unregisterReceiver(receiver)
            receiverRegistered = false
        }catch (e: Exception){
            receiverRegistered = false
        }
        bluetoothAdapter?.cancelDiscovery()
//        stopServerSocket()
//        stopClientSocket()
    }

    companion object {
        private val MY_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66")
        private const val SERVICE_NAME = "myserversocket"
    }
}