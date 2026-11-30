package com.sudo.bluetoothchat

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.sudo.bluetoothchat.ui.theme.BluetoothChatTheme
import dagger.hilt.android.AndroidEntryPoint


@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val connect = results[Manifest.permission.BLUETOOTH_CONNECT] == true
        val scan    = results[Manifest.permission.BLUETOOTH_SCAN] == true
        println("DEBUG => permissions: CONNECT=$connect SCAN=$scan")
        if (connect) requestEnableBluetooth()
    }

    private val enableBtLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            println("DEBUG => Bluetooth enabled successfully")
        } else {
            println("DEBUG => User refused to enable Bluetooth")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestBluetoothPermissions()

        setContent {
            BluetoothChatTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    MainScreen(
                        onDeviceClick = { device ->
                            device?.let {
                                Toast.makeText(this, it?.name?.toString(), Toast.LENGTH_SHORT).show()
                            }
                        },
                        innerPadding = innerPadding
                    )
                }
            }
        }
    }

    private fun requestBluetoothPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            requestEnableBluetooth()
            return
        }
        val neededPermissions = buildList {
            if (ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.BLUETOOTH_CONNECT
                ) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.BLUETOOTH_CONNECT)

            if (ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.BLUETOOTH_SCAN
                ) != PackageManager.PERMISSION_GRANTED
            ) add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (neededPermissions.isEmpty()) {
            requestEnableBluetooth()
        } else {
            permissionsLauncher.launch(neededPermissions.toTypedArray())
        }
    }

    private fun requestEnableBluetooth() {
        val adapter = (getSystemService(BLUETOOTH_SERVICE) as android.bluetooth.BluetoothManager).adapter
        if (adapter != null && !adapter.isEnabled) {
            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        }
    }

}
