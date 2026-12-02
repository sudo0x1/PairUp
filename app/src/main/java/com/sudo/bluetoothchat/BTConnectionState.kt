package com.sudo.bluetoothchat

import android.bluetooth.BluetoothDevice

sealed interface BTConnectionState {
    data object Disconnected : BTConnectionState
    data object Connecting   : BTConnectionState
    data class  Connected(val device: BluetoothDevice) : BTConnectionState
    data class  Failed(val reason: String) : BTConnectionState
}