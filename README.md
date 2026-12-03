# 📱 PairUp

A lightweight peer-to-peer Android messaging application that enables real-time device discovery, connection management, and chat communication over Bluetooth RFCOMM sockets.

## 🚀 Features

- 🔍 **Device Discovery**: Discover nearby Bluetooth devices in real time using `BroadcastReceiver`.
- 🔗 **Paired Devices**: Quick connection to previously bonded devices.
- 💬 **Real-time Chat**: Bi-directional text messaging over insecure RFCOMM sockets.
- 🛡️ **Runtime Permissions**: Fully compliant permission handling for Android 12+ (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`) and legacy Android versions.
- 🎨 **Modern UI**: Jetpack Compose with Material 3 and Navigation Compose.

## 🛠️ Tech Stack & Architecture

- **Language**: Kotlin
- **UI**: Jetpack Compose & Material 3
- **Navigation**: Jetpack Navigation Compose
- **Architecture**: MVVM with unidirectional data flow
- **Dependency Injection**: Dagger Hilt
- **Async & State**: Kotlin Coroutines & `StateFlow`
- **Bluetooth Stack**: `BluetoothAdapter`, `BluetoothServerSocket`, `BluetoothSocket`

## ⚙️ Bluetooth Setup & Reference

Based on official [Android Bluetooth Setup Documentation](https://developer.android.com/develop/connectivity/bluetooth/setup):

1. **Verify Support**: Retrieve `BluetoothAdapter` from `BluetoothManager`. A `null` return indicates no Bluetooth hardware support on the device.
   ```kotlin
   val bluetoothManager = getSystemService(BluetoothManager::class.java)
   val bluetoothAdapter = bluetoothManager.adapter
   ```
2. **Enable Bluetooth**: Prompt the user to enable Bluetooth if it is disabled using `Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)`.
   ```kotlin
   if (bluetoothAdapter?.isEnabled == false) {
       val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
       startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT)
   }
   ```
3. **State Monitoring**: System broadcasts `ACTION_STATE_CHANGED` with `EXTRA_STATE` (`STATE_ON`, `STATE_OFF`, `STATE_TURNING_ON`, `STATE_TURNING_OFF`) to track state transitions dynamically.

## 🔐 Required Permissions

- **Android 12+**: `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (`neverForLocation`)
- **Android 11 & lower**: `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION`
