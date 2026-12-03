package com.sudo.bluetoothchat.data

data class Message(val text: String, val time: Long = System.currentTimeMillis(), val isOutgoing: Boolean)