package com.sudo.bluetoothchat


sealed class BTConnectionState {
    object Disconnected : BTConnectionState()
    object Listening : BTConnectionState()
    object Connecting : BTConnectionState()
    data class Connected(val deviceName: String) : BTConnectionState()
}