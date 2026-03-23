package com.dglab.coyotev3.ui

import android.app.Application
import android.bluetooth.BluetoothDevice
import androidx.lifecycle.AndroidViewModel
import com.dglab.coyotev3.domain.ConnectionState
import com.dglab.coyotev3.ble.CoyoteBleClient
import com.dglab.coyotev3.domain.BleDeviceItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MainUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val statusMessage: String = "就绪",
    val devices: List<BleDeviceItem> = emptyList(),
    val batteryLevel: Int? = null,
    val lastNotifyHex: String = "",
    val logs: List<String> = listOf("应用已启动")
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val bleClient = CoyoteBleClient(application)
    private val discoveredDevices = linkedMapOf<String, BluetoothDevice>()

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    fun startScan() {
        _state.update {
            it.copy(
                connectionState = ConnectionState.Scanning,
                statusMessage = "扫描中..."
            )
        }
        appendLog("开始扫描设备")
        discoveredDevices.clear()

        bleClient.startScan(
            onDeviceFound = { device ->
                val address = device.address
                discoveredDevices[address] = device
                _state.update { current ->
                    current.copy(
                        devices = discoveredDevices.values.map { found ->
                            BleDeviceItem(
                                name = found.name ?: "Unknown",
                                address = found.address
                            )
                        }
                    )
                }
            },
            onError = { message ->
                appendLog(message)
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.Failed(message),
                        statusMessage = message
                    )
                }
            }
        )
    }

    fun stopScan() {
        bleClient.stopScan()
        appendLog("停止扫描")
        _state.update {
            if (it.connectionState == ConnectionState.Scanning) {
                it.copy(connectionState = ConnectionState.Disconnected, statusMessage = "已停止扫描")
            } else {
                it
            }
        }
    }

    fun connect(address: String) {
        val device = discoveredDevices[address] ?: return
        appendLog("开始连接 ${device.name ?: address}")
        _state.update {
            it.copy(
                connectionState = ConnectionState.Connecting(device.name),
                statusMessage = "连接中..."
            )
        }

        bleClient.connect(
            device = device,
            onConnected = { name ->
                appendLog("已连接 ${name ?: address}")
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.Connected(name),
                        statusMessage = "已连接"
                    )
                }
            },
            onDisconnected = {
                appendLog("设备断开")
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.Disconnected,
                        statusMessage = "已断开"
                    )
                }
            },
            onError = { message ->
                appendLog(message)
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.Failed(message),
                        statusMessage = message
                    )
                }
            },
            onNotifyData = { bytes ->
                _state.update { it.copy(lastNotifyHex = bytes.toHexString()) }
            },
            onBatteryData = { level ->
                if (level >= 0) {
                    appendLog("电量: $level")
                    _state.update { it.copy(batteryLevel = level) }
                }
            }
        )
    }

    fun disconnect() {
        bleClient.disconnect()
        appendLog("手动断开连接")
        _state.update {
            it.copy(connectionState = ConnectionState.Disconnected, statusMessage = "已断开")
        }
    }

    private fun appendLog(log: String) {
        _state.update { it.copy(logs = (it.logs + log).takeLast(50)) }
    }

    private fun ByteArray.toHexString(): String = joinToString(separator = "") { "%02X".format(it) }
}
