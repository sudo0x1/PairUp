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
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

@HiltViewModel
class BluetoothViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    val bluetoothAdapter: BluetoothAdapter? = bluetoothManager.adapter

    private val _boundDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val boundDevices: StateFlow<List<BluetoothDevice>> = _boundDevices.asStateFlow()

    private val _scanDevices = MutableStateFlow<List<BluetoothDevice>>(emptyList())
    val scanDevices: StateFlow<List<BluetoothDevice>> = _scanDevices.asStateFlow()

     private val _isScanning = MutableStateFlow<Boolean>(true)
    val isScanning = _isScanning.asStateFlow()
    private val MY_UUID = UUID.randomUUID()
    private val SERVICE_NAME = "myserversocket"
    private val receiver = object : BroadcastReceiver() {

        override fun onReceive(context: Context, intent: Intent) {
            val action: String? = intent.action
            when(action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE, android.bluetooth.BluetoothDevice::class.java)
                    } else {
                        intent.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE)
                    }
                    val deviceName = device?.name ?: "Unknown"
                    val deviceHardwareAddress = device?.address ?: "Unknown"
                    device?.let { currentDevice ->
                        _scanDevices.update { devices ->
                            if(devices.any{ it.address == currentDevice.address }) devices
                            else devices + currentDevice
                        }
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    _isScanning.update { true }
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.update { false }
                }
            }
        }
    }


    private var mmServerSocket: BluetoothServerSocket?   = null
    private var clientSocket: BluetoothSocket? = null
    private var acceptJob: Job? = null
    private var connectJob: Job? = null


    private fun startServerSocket(){
        acceptJob?.cancel()
        acceptJob = viewModelScope.launch(Dispatchers.IO) {
            var shouldLoop = true
            while (shouldLoop) {
                mmServerSocket = bluetoothAdapter?.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, MY_UUID)
                val socket: BluetoothSocket? = try {
                    mmServerSocket?.accept()
                } catch (e: IOException) {
                    Log.e("DEBUG", "Socket's accept() method failed", e)
                    shouldLoop = false
                    null
                }
                socket?.also {
//                    manageMyConnectedSocket(it)
                    mmServerSocket?.close()
                    shouldLoop = false
                }
            }
        }
    }
    private fun stopServerSocket(){
        try {
            mmServerSocket?.close()
        } catch (e: IOException) {
            Log.e("DEBUG", "Could not close server socket", e)
        }
        mmServerSocket = null
        acceptJob?.cancel()
        acceptJob = null
    }

    fun connectToServerSocket(device: BluetoothDevice){
        connectJob?.cancel()
        connectJob = viewModelScope.launch {
            try {
                startServerSocket()
                clientSocket = withContext(Dispatchers.IO) {
                    device.createRfcommSocketToServiceRecord(MY_UUID)
                }
                bluetoothAdapter?.cancelDiscovery()
                clientSocket?.let { socket ->
                    socket.connect()
//                manageMyConnectedSocket(socket)
                }
            }catch (e: Exception){

            }
        }
    }

    private fun stopClientSocket(){
        try {
            clientSocket?.close()
        } catch (e: IOException) {
            Log.e("DEBUG", "Could not close server socket", e)
        }
        clientSocket = null
        connectJob?.cancel()
        connectJob = null
    }



    init {
        queryPairedDevices()
        registerBroadcast()
//        startRemoteDeviceDiscovery()
        startServerSocket()
    }


    private fun queryPairedDevices(){
        val pairedDevices = bluetoothAdapter?.bondedDevices
        _boundDevices.update {
            pairedDevices?.toMutableList().orEmpty()
        }
    }

    private fun registerBroadcast(){
        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
        context.registerReceiver(receiver, filter)
    }

     fun startRemoteDeviceDiscovery(){
        bluetoothAdapter?.startDiscovery()
         println("DEBUG => startDiscovery")
         queryPairedDevices()
     }

    fun stopDiscovery() {
        bluetoothAdapter?.cancelDiscovery()
        _isScanning.value = false
        println("DEBUG => stop scan and cancelDiscovery")
    }

    override fun onCleared() {
        super.onCleared()
        if(receiver!=null)
            context.unregisterReceiver(receiver)
        bluetoothAdapter?.cancelDiscovery()
        println("DEBUG => unregisterReceiver and cancelDiscovery")
        stopServerSocket()
        stopClientSocket()
    }
}
