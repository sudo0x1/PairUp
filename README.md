# 📱 PairUp

A modern Android application for discovering nearby Bluetooth devices, managing paired devices, and establishing peer-to-peer RFCOMM socket connections. Built using **Jetpack Compose**, **Material 3**, **Kotlin Coroutines & Flow**, and **Dagger Hilt**.

---

## 🚀 Features

- 🔍 **Bluetooth Device Scanning**: Real-time discovery of nearby Bluetooth devices via system `BroadcastReceiver`.
- 🔗 **Paired Device Management**: Quick view and interaction with previously bonded Bluetooth devices.
- ⚡ **RFCOMM Connection Handling**: Asynchronous server (`BluetoothServerSocket`) and client (`BluetoothSocket`) connection setup using Kotlin Coroutines.
- 🎨 **Modern Material 3 UI**: Clean, responsive UI with device status indicators, smooth animations, and empty state support.
- 🛡️ **Dynamic Runtime Permissions**: Fully compliant permission requests for Android 12+ (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`) and backward compatibility for legacy Android versions.
- 🏗️ **Clean Architecture & MVVM**: Unidirectional data flow using Kotlin `StateFlow` and `@HiltViewModel` dependency injection.

---

## 🛠️ Tech Stack & Architecture

- **Language**: [Kotlin](https://kotlinlang.org/) (v2.2.10)
- **UI Framework**: [Jetpack Compose](https://developer.android.com/jetpack/compose) with [Material 3](https://m3.material.io/)
- **Architecture**: MVVM (Model-View-ViewModel)
- **Dependency Injection**: [Dagger Hilt](https://dagger.dev/hilt/) (v2.60.1)
- **Asynchronous & State**: Kotlin Coroutines & `StateFlow`
- **Build System**: Gradle with Version Catalog (`libs.versions.toml`) & AGP 9.3.3
- **Min SDK**: API Level 24 (Android 7.0)
- **Target SDK**: API Level 37 (Android 17)

---

## 📚 Official Android Bluetooth Documentation & Technical Guide

This project is built according to official [Android Developer Bluetooth Documentation](https://developer.android.com/develop/connectivity/bluetooth/index). Below is a summary of the core Android Bluetooth concepts and APIs utilized.

### 🔑 Key Classes & Interfaces

- **`BluetoothAdapter`**: Represents the local Bluetooth radio. Entry point for all Bluetooth interactions (querying paired devices, initiating discovery, opening server sockets).
- **`BluetoothDevice`**: Represents a remote device. Used to query device metadata (name, MAC address) and request connections.
- **`BluetoothServerSocket`**: Open server socket that listens for incoming connection requests (via `listenUsingInsecureRfcommWithServiceRecord`).
- **`BluetoothSocket`**: Socket interface allowing input/output stream data transfer between connected devices over an RFCOMM channel.

---

### 🔍 Finding Bluetooth Devices

1. **Querying Paired Devices**:
   ```kotlin
   val pairedDevices: Set<BluetoothDevice>? = bluetoothAdapter?.bondedDevices
   ```
2. **Discovering Nearby Devices**:
   - Device discovery is triggered via `bluetoothAdapter.startDiscovery()`.
   - Results are received asynchronously by registering a `BroadcastReceiver` for `BluetoothDevice.ACTION_FOUND`.
   - **Performance Note**: Discovery consumes significant RF resources. `cancelDiscovery()` must be called before establishing connections.

---

### ⚡ RFCOMM Connection Workflow

Android Classic Bluetooth uses RFCOMM channels for point-to-point data communication:

#### 1. Server Side (`BluetoothServerSocket`)
- Creates a listening socket using `listenUsingInsecureRfcommWithServiceRecord(serviceName, uuid)`.
- Invokes blocking `accept()` inside a background thread (`Dispatchers.IO`).
- Returns a connected `BluetoothSocket` once a client with matching `UUID` connects.

#### 2. Client Side (`BluetoothSocket`)
- Obtains socket reference via `device.createRfcommSocketToServiceRecord(uuid)`.
- Cancels ongoing discovery via `cancelDiscovery()`.
- Calls blocking `connect()` on a background thread (`Dispatchers.IO`).

---

### 🛡️ Runtime Permissions Guide

Android Bluetooth permissions depend on the target SDK version:

#### Android 12 (API level 31) and Higher
| Permission | Description |
| :--- | :--- |
| `BLUETOOTH_CONNECT` | Required to communicate with already-paired Bluetooth devices. |
| `BLUETOOTH_SCAN` | Required to discover nearby Bluetooth devices. |
| `BLUETOOTH_ADVERTISE` | Required to make the current device discoverable to others. |

> 💡 **`neverForLocation` Flag**: Added to `BLUETOOTH_SCAN` in `AndroidManifest.xml` to declare that Bluetooth scan results are not used for physical location derivation.

#### Android 11 (API level 30) and Lower
- `android.permission.BLUETOOTH` & `android.permission.BLUETOOTH_ADMIN`
- `android.permission.ACCESS_FINE_LOCATION` or `ACCESS_COARSE_LOCATION`

---

### 🔗 Official Documentation Links

- [Android Bluetooth Overview](https://developer.android.com/develop/connectivity/bluetooth/index)
- [Find Bluetooth Devices](https://developer.android.com/develop/connectivity/bluetooth/find-bluetooth-devices)
- [Connect Bluetooth Devices](https://developer.android.com/develop/connectivity/bluetooth/connect-bluetooth-devices)
- [Bluetooth Permissions Guide](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions)

