package com.sudo.bluetoothchat



import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Long.toChatTime(): String {
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(this))
    val date = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(this))
    val today = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())

    return if (date == today) time else "$date $time"
}
