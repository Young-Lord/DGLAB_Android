package com.dglab.coyotev3.ui

import android.app.Application
import android.bluetooth.BluetoothDevice
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dglab.coyotev3.domain.ConnectionState
import com.dglab.coyotev3.ble.BlePermissions
import com.dglab.coyotev3.ble.CoyoteBleClient
import com.dglab.coyotev3.domain.BleDeviceItem
import com.dglab.coyotev3.domain.PulseScheduler
import com.dglab.coyotev3.protocol.BfCommandInput
import com.dglab.coyotev3.protocol.V3ProtocolCodec
import com.dglab.coyotev3.protocol.WavePreset
import com.dglab.coyotev3.protocol.WavePresets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class MainUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val statusMessage: String = "就绪",
    val devices: List<BleDeviceItem> = emptyList(),
    val batteryLevel: Int? = null,
    val lastNotifyHex: String = "",
    val deviceStrengthA: Int = 0,
    val deviceStrengthB: Int = 0,
    val isSending: Boolean = false,
    val softLimitA: Int = 120,
    val softLimitB: Int = 120,
    val selectedPresetId: String = WavePresets.breathing.id,
    val presets: List<WavePreset> = WavePresets.all,
    val permissionSummary: String = "权限状态: 未检查",
    val logs: List<String> = listOf("应用已启动")
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val bleClient = CoyoteBleClient(application)
    private val scheduler = PulseScheduler(sendB0 = bleClient::write)
    private val discoveredDevices = linkedMapOf<String, BluetoothDevice>()
    private val discoveredNames = linkedMapOf<String, String?>()
    private var scanWatchdogJob: Job? = null

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    init {
        val preset = _state.value.presets.first()
        scheduler.setWaveFrames(preset.frames, preset.frames)
    }

    fun startScan() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appendLog("权限策略: Android 12+ 使用 Nearby devices (SCAN/CONNECT), 不依赖定位权限")
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appendLog("权限策略: Android 10/11 需要前台+后台定位权限用于后台扫描")
        } else {
            appendLog("权限策略: Android 9 及以下需要前台定位权限")
        }

        val missing = BlePermissions.missingPermissions(getApplication())
        if (missing.isNotEmpty()) {
            val message = "缺少权限: ${missing.joinToString { BlePermissions.shortName(it) }}"
            appendLog(message)
            _state.update {
                it.copy(
                    connectionState = ConnectionState.Failed(message),
                    statusMessage = message
                )
            }
            return
        }

        _state.update {
            it.copy(
                connectionState = ConnectionState.Scanning,
                statusMessage = "扫描中..."
            )
        }
        appendLog("开始扫描设备")
        discoveredDevices.clear()
        discoveredNames.clear()

        bleClient.startScan(
            onDeviceFound = { device, advertisedName ->
                val address = device.address
                discoveredDevices[address] = device
                discoveredNames[address] = advertisedName ?: device.name
                appendLog("发现设备: ${(advertisedName ?: device.name) ?: "Unknown"} / $address")
                _state.update { current ->
                    current.copy(
                        devices = discoveredDevices.values.map { found ->
                            val foundAddress = found.address
                            BleDeviceItem(
                                name = discoveredNames[foundAddress] ?: found.name ?: "Unknown",
                                address = foundAddress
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
            },
            onLog = ::appendLog
        )

        scanWatchdogJob?.cancel()
        scanWatchdogJob = viewModelScope.launch {
            delay(10_000)
            if (_state.value.connectionState == ConnectionState.Scanning && _state.value.devices.isEmpty()) {
                appendLog("10秒内未发现设备。请检查: 1) 手机蓝牙已开 2) 设备在广播 3) 已授予扫描权限 4) 系统定位服务已开")
            }
        }
    }

    fun stopScan() {
        scanWatchdogJob?.cancel()
        scanWatchdogJob = null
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
        scanWatchdogJob?.cancel()
        scanWatchdogJob = null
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
                val bfDefaults = V3ProtocolCodec.encodeBf(
                    BfCommandInput(
                        softLimitA = _state.value.softLimitA,
                        softLimitB = _state.value.softLimitB,
                        freqBalanceA = 100,
                        freqBalanceB = 100,
                        strengthBalanceA = 100,
                        strengthBalanceB = 100
                    )
                )
                bleClient.write(bfDefaults)
                appendLog("已连接 ${name ?: address}")
                appendLog("已下发 BF 默认软上限")
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.Connected(name),
                        statusMessage = "已连接"
                    )
                }
            },
            onDisconnected = {
                scheduler.stop()
                appendLog("设备断开")
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.Disconnected,
                        statusMessage = "已断开",
                        isSending = false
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
                val b1 = V3ProtocolCodec.decodeB1(bytes)
                if (b1 != null) {
                    scheduler.onB1(b1)
                    _state.update {
                        it.copy(
                            deviceStrengthA = b1.strengthA,
                            deviceStrengthB = b1.strengthB
                        )
                    }
                }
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
        scanWatchdogJob?.cancel()
        scanWatchdogJob = null
        scheduler.stop()
        bleClient.disconnect()
        appendLog("手动断开连接")
        _state.update {
            it.copy(
                connectionState = ConnectionState.Disconnected,
                statusMessage = "已断开",
                isSending = false
            )
        }
    }

    fun startSending() {
        scheduler.start(viewModelScope)
        appendLog("开始 100ms 周期发送 B0")
        _state.update { it.copy(isSending = true) }
    }

    fun stopSending() {
        scheduler.stop()
        appendLog("停止发送 B0")
        _state.update { it.copy(isSending = false) }
    }

    fun incrementA() {
        scheduler.adjustStrength(deltaA = 1)
        appendLog("A 通道请求 +1")
    }

    fun decrementA() {
        scheduler.adjustStrength(deltaA = -1)
        appendLog("A 通道请求 -1")
    }

    fun incrementB() {
        scheduler.adjustStrength(deltaB = 1)
        appendLog("B 通道请求 +1")
    }

    fun decrementB() {
        scheduler.adjustStrength(deltaB = -1)
        appendLog("B 通道请求 -1")
    }

    fun emergencyStop() {
        scheduler.emergencyStop()
        appendLog("触发紧急停止，等待下一个周期写入")
    }

    fun selectPreset(presetId: String) {
        val preset = _state.value.presets.firstOrNull { it.id == presetId } ?: return
        scheduler.setWaveFrames(preset.frames, preset.frames)
        _state.update { it.copy(selectedPresetId = presetId) }
        appendLog("切换波形为 ${preset.label}")
    }

    fun applySoftLimit(softA: Int, softB: Int) {
        val safeA = softA.coerceIn(0, 200)
        val safeB = softB.coerceIn(0, 200)
        val command = V3ProtocolCodec.encodeBf(
            BfCommandInput(
                softLimitA = safeA,
                softLimitB = safeB,
                freqBalanceA = 100,
                freqBalanceB = 100,
                strengthBalanceA = 100,
                strengthBalanceB = 100
            )
        )
        val ok = bleClient.write(command)
        _state.update { it.copy(softLimitA = safeA, softLimitB = safeB) }
        appendLog(if (ok) "已更新软上限 A=$safeA B=$safeB" else "软上限写入失败，请检查连接")
    }

    fun onPermissionResult(result: Map<String, Boolean>) {
        val summary = result.entries.joinToString(separator = ", ") { (permission, granted) ->
            "${BlePermissions.shortName(permission)}=${if (granted) "granted" else "denied"}"
        }
        appendLog("权限结果: $summary")
        _state.update {
            it.copy(permissionSummary = "权限状态: $summary")
        }
    }

    private fun appendLog(log: String) {
        _state.update { it.copy(logs = (it.logs + log).takeLast(50)) }
    }

    private fun ByteArray.toHexString(): String = joinToString(separator = "") { "%02X".format(it) }
}
