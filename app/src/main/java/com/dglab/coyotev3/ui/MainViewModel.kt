package com.dglab.coyotev3.ui

import android.app.Application
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dglab.coyotev3.ble.BlePermissions
import com.dglab.coyotev3.ble.CoyoteBleClient
import com.dglab.coyotev3.control.ACTION_EXTERNAL_COMMAND
import com.dglab.coyotev3.control.ACTION_EXTERNAL_RESULT
import com.dglab.coyotev3.control.EXTRA_EXTERNAL_COMMAND
import com.dglab.coyotev3.control.EXTRA_EXTERNAL_PARAMS_JSON
import com.dglab.coyotev3.control.EXTRA_EXTERNAL_REQUEST_ID
import com.dglab.coyotev3.control.EXTRA_EXTERNAL_RESPONSE_JSON
import com.dglab.coyotev3.control.EXTRA_EXTERNAL_TOKEN
import com.dglab.coyotev3.control.ExternalWebSocketServer
import com.dglab.coyotev3.data.AppSettingsStore
import com.dglab.coyotev3.domain.BleDeviceItem
import com.dglab.coyotev3.domain.ConnectionState
import com.dglab.coyotev3.domain.PulseScheduler
import com.dglab.coyotev3.protocol.BfCommandInput
import com.dglab.coyotev3.protocol.V3ProtocolCodec
import com.dglab.coyotev3.protocol.WavePreset
import com.dglab.coyotev3.protocol.WavePresets
import com.dglab.coyotev3.tiles.OutputTileSync
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

const val EXTERNAL_WS_PORT = 17327

enum class MainPage {
    Control,
    External
}

data class MainUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val statusMessage: String = "就绪",
    val devices: List<BleDeviceItem> = emptyList(),
    val batteryLevel: Int? = null,
    val lastNotifyHex: String = "",
    val deviceStrengthA: Int = 0,
    val deviceStrengthB: Int = 0,
    val isSending: Boolean = false,
    val globalMaxA: Int = 120,
    val globalMaxB: Int = 120,
    val freqBalanceA: Int = 160,
    val freqBalanceB: Int = 160,
    val strengthBalanceA: Int = 0,
    val strengthBalanceB: Int = 0,
    val selectedPresetId: String = WavePresets.breathing.id,
    val presets: List<WavePreset> = WavePresets.all,
    val permissionSummary: String = "权限状态: 未检查",
    val favoriteDeviceAddresses: Set<String> = emptySet(),
    val autoStartEnabled: Boolean = false,
    val externalIntentEnabled: Boolean = false,
    val externalWsEnabled: Boolean = false,
    val externalToken: String? = null,
    val mainPage: MainPage = MainPage.Control,
    val logs: List<String> = listOf("应用已启动")
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val bleClient = CoyoteBleClient(application)
    private val settingsStore = AppSettingsStore(application)
    private val scheduler = PulseScheduler(sendB0 = bleClient::write)
    private val discoveredDevices = linkedMapOf<String, BluetoothDevice>()
    private val discoveredNames = linkedMapOf<String, String?>()
    private var scanWatchdogJob: Job? = null
    private var autoConnectTargetAddress: String? = null
    private var externalWsServer: ExternalWebSocketServer? = null

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    init {
        val preset = _state.value.presets.first()
        scheduler.setWaveFrames(preset.frames, preset.frames)

        val globalMaxA = settingsStore.getGlobalMaxA().coerceIn(0, 200)
        val globalMaxB = settingsStore.getGlobalMaxB().coerceIn(0, 200)
        val freqBalanceA = settingsStore.getFreqBalanceA().coerceIn(0, 255)
        val freqBalanceB = settingsStore.getFreqBalanceB().coerceIn(0, 255)
        val strengthBalanceA = settingsStore.getStrengthBalanceA().coerceIn(0, 255)
        val strengthBalanceB = settingsStore.getStrengthBalanceB().coerceIn(0, 255)

        scheduler.setGlobalMax(globalMaxA, globalMaxB)

        _state.update {
            it.copy(
                favoriteDeviceAddresses = settingsStore.getFavoriteDevices(),
                autoStartEnabled = settingsStore.isAutoStartEnabled(),
                externalIntentEnabled = settingsStore.isExternalIntentEnabled(),
                externalWsEnabled = settingsStore.isExternalWsEnabled(),
                externalToken = settingsStore.getExternalToken(),
                globalMaxA = globalMaxA,
                globalMaxB = globalMaxB,
                freqBalanceA = freqBalanceA,
                freqBalanceB = freqBalanceB,
                strengthBalanceA = strengthBalanceA,
                strengthBalanceB = strengthBalanceB
            )
        }

        if (_state.value.externalWsEnabled) {
            startExternalWsServer()
        }
    }

    fun setMainPage(page: MainPage) {
        _state.update { it.copy(mainPage = page) }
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
        autoConnectTargetAddress = null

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

                val shouldAutoConnect =
                    _state.value.favoriteDeviceAddresses.contains(address) &&
                        _state.value.connectionState == ConnectionState.Scanning &&
                        autoConnectTargetAddress == null
                if (shouldAutoConnect) {
                    autoConnectTargetAddress = address
                    appendLog("命中星标设备 $address，自动连接")
                    connect(address)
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
        autoConnectTargetAddress = null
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
        autoConnectTargetAddress = address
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
                appendLog("已连接 ${name ?: address}")
                _state.update {
                    it.copy(
                        connectionState = ConnectionState.Connected(name),
                        statusMessage = "已连接"
                    )
                }
                writeBfSettings("连接后")
                if (settingsStore.isOutputEnabled()) {
                    startSending()
                }
            },
            onDisconnected = {
                autoConnectTargetAddress = null
                scheduler.stop()
                settingsStore.setOutputEnabled(false)
                OutputTileSync.requestRefresh(getApplication())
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
                autoConnectTargetAddress = null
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
        autoConnectTargetAddress = null
        scheduler.stop()
        settingsStore.setOutputEnabled(false)
        OutputTileSync.requestRefresh(getApplication())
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
        settingsStore.setOutputEnabled(true)
        OutputTileSync.requestRefresh(getApplication())
        appendLog("开始 100ms 周期发送 B0")
        _state.update { it.copy(isSending = true) }
    }

    fun stopSending() {
        scheduler.stop()
        settingsStore.setOutputEnabled(false)
        OutputTileSync.requestRefresh(getApplication())
        appendLog("停止发送 B0")
        _state.update { it.copy(isSending = false) }
    }

    fun setOutputEnabled(enabled: Boolean) {
        if (enabled) {
            startSending()
        } else {
            stopSending()
        }
    }

    fun toggleFavorite(address: String) {
        val updated = _state.value.favoriteDeviceAddresses.toMutableSet().apply {
            if (contains(address)) {
                remove(address)
                appendLog("已取消星标 $address")
            } else {
                add(address)
                appendLog("已星标 $address")
            }
        }
        settingsStore.setFavoriteDevices(updated)
        _state.update { it.copy(favoriteDeviceAddresses = updated) }
    }

    fun setAutoStartEnabled(enabled: Boolean) {
        settingsStore.setAutoStartEnabled(enabled)
        _state.update { it.copy(autoStartEnabled = enabled) }
        appendLog(if (enabled) "已开启开机自启动" else "已关闭开机自启动")
    }

    fun incrementA() {
        val target = (_state.value.deviceStrengthA + 1).coerceAtMost(_state.value.globalMaxA)
        scheduler.setStrengthAbsolute(strengthA = target)
        appendLog("A 通道目标强度 -> $target")
    }

    fun decrementA() {
        val target = (_state.value.deviceStrengthA - 1).coerceAtLeast(0)
        scheduler.setStrengthAbsolute(strengthA = target)
        appendLog("A 通道目标强度 -> $target")
    }

    fun incrementB() {
        val target = (_state.value.deviceStrengthB + 1).coerceAtMost(_state.value.globalMaxB)
        scheduler.setStrengthAbsolute(strengthB = target)
        appendLog("B 通道目标强度 -> $target")
    }

    fun decrementB() {
        val target = (_state.value.deviceStrengthB - 1).coerceAtLeast(0)
        scheduler.setStrengthAbsolute(strengthB = target)
        appendLog("B 通道目标强度 -> $target")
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

    fun setGlobalMax(maxA: Int, maxB: Int) {
        val safeA = maxA.coerceIn(0, 200)
        val safeB = maxB.coerceIn(0, 200)
        settingsStore.setGlobalMax(safeA, safeB)
        scheduler.setGlobalMax(safeA, safeB)
        _state.update { it.copy(globalMaxA = safeA, globalMaxB = safeB) }
        appendLog("已更新全局最大值 A=$safeA B=$safeB")
        writeBfSettings("参数更新")
    }

    fun setFreqBalance(balanceA: Int, balanceB: Int) {
        val safeA = balanceA.coerceIn(0, 255)
        val safeB = balanceB.coerceIn(0, 255)
        settingsStore.setFreqBalance(safeA, safeB)
        _state.update { it.copy(freqBalanceA = safeA, freqBalanceB = safeB) }
        appendLog("已更新频率平衡 A=$safeA B=$safeB")
        writeBfSettings("参数更新")
    }

    fun setStrengthBalance(balanceA: Int, balanceB: Int) {
        val safeA = balanceA.coerceIn(0, 255)
        val safeB = balanceB.coerceIn(0, 255)
        settingsStore.setStrengthBalance(safeA, safeB)
        _state.update { it.copy(strengthBalanceA = safeA, strengthBalanceB = safeB) }
        appendLog("已更新强度平衡 A=$safeA B=$safeB")
        writeBfSettings("参数更新")
    }

    fun setExternalIntentEnabled(enabled: Boolean) {
        settingsStore.setExternalIntentEnabled(enabled)
        _state.update { it.copy(externalIntentEnabled = enabled) }
        appendLog(if (enabled) "已开启 Intent 外部调用" else "已关闭 Intent 外部调用")
    }

    fun setExternalWsEnabled(enabled: Boolean) {
        settingsStore.setExternalWsEnabled(enabled)
        _state.update { it.copy(externalWsEnabled = enabled) }
        if (enabled) {
            startExternalWsServer()
        } else {
            stopExternalWsServer()
        }
    }

    fun generateExternalToken() {
        val token = UUID.randomUUID().toString().replace("-", "")
        settingsStore.setExternalToken(token)
        _state.update { it.copy(externalToken = token) }
        appendLog("已生成外部调用 token")
    }

    fun deleteExternalToken() {
        settingsStore.setExternalToken(null)
        _state.update { it.copy(externalToken = null) }
        appendLog("已删除外部调用 token")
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

    fun handleExternalIntent(intent: Intent): Boolean {
        if (intent.action != ACTION_EXTERNAL_COMMAND) {
            return false
        }
        if (!_state.value.externalIntentEnabled) {
            return true
        }

        val requestId = intent.getStringExtra(EXTRA_EXTERNAL_REQUEST_ID)
        val token = intent.getStringExtra(EXTRA_EXTERNAL_TOKEN)
        val command = intent.getStringExtra(EXTRA_EXTERNAL_COMMAND)
        val paramsJson = intent.getStringExtra(EXTRA_EXTERNAL_PARAMS_JSON)
        val params = parseOptionalJson(paramsJson)

        val response = executeExternalCommand(token = token, command = command, params = params)
        requestId?.let { response.put("requestId", it) }

        getApplication<Application>().sendBroadcast(
            Intent(ACTION_EXTERNAL_RESULT)
                .putExtra(EXTRA_EXTERNAL_REQUEST_ID, requestId)
                .putExtra(EXTRA_EXTERNAL_RESPONSE_JSON, response.toString())
        )
        return true
    }

    private fun executeExternalCommand(token: String?, command: String?, params: JSONObject?): JSONObject {
        val stateSnapshot = _state.value
        val configuredToken = stateSnapshot.externalToken
        if (configuredToken.isNullOrBlank()) {
            return errorResponse("token_not_configured", "请先在应用内生成 token")
        }
        if (token.isNullOrBlank() || token != configuredToken) {
            return errorResponse("unauthorized", "token 无效")
        }

        return when (command?.trim()?.lowercase()) {
            "get_connection_status", "get_status" -> okResponse(
                JSONObject()
                    .put("connected", stateSnapshot.connectionState is ConnectionState.Connected)
                    .put("connectionState", stateSnapshot.connectionState.toUiText())
                    .put("isSending", stateSnapshot.isSending)
            )

            "get_strength" -> okResponse(
                JSONObject()
                    .put("a", stateSnapshot.deviceStrengthA)
                    .put("b", stateSnapshot.deviceStrengthB)
                    .put("maxA", stateSnapshot.globalMaxA)
                    .put("maxB", stateSnapshot.globalMaxB)
            )

            "get_waveform" -> okResponse(
                JSONObject()
                    .put("presetId", stateSnapshot.selectedPresetId)
            )

            "set_strength" -> {
                if (stateSnapshot.connectionState !is ConnectionState.Connected) {
                    return errorResponse("not_connected", "设备未连接")
                }
                val targetA = params?.optInt("a")?.takeIf { params.has("a") }
                val targetB = params?.optInt("b")?.takeIf { params.has("b") }
                if (targetA == null && targetB == null) {
                    return errorResponse("invalid_params", "set_strength 需要 a 或 b")
                }
                targetA?.let {
                    scheduler.setStrengthAbsolute(strengthA = it.coerceIn(0, stateSnapshot.globalMaxA))
                }
                targetB?.let {
                    scheduler.setStrengthAbsolute(strengthB = it.coerceIn(0, stateSnapshot.globalMaxB))
                }
                appendLog("外部调用: 设置强度 A=${targetA ?: "-"} B=${targetB ?: "-"}")
                okResponse(JSONObject().put("queued", true))
            }

            "set_waveform" -> {
                val presetId = params?.optString("presetId")?.ifBlank { null }
                    ?: params?.optString("waveform")?.ifBlank { null }
                if (presetId.isNullOrBlank()) {
                    return errorResponse("invalid_params", "set_waveform 需要 presetId")
                }
                val preset = stateSnapshot.presets.firstOrNull { it.id == presetId }
                    ?: return errorResponse("invalid_params", "未知波形 $presetId")
                scheduler.setWaveFrames(preset.frames, preset.frames)
                _state.update { it.copy(selectedPresetId = preset.id) }
                appendLog("外部调用: 切换波形为 ${preset.label}")
                okResponse(JSONObject().put("presetId", preset.id))
            }

            "start_output", "enable_output" -> {
                if (stateSnapshot.connectionState !is ConnectionState.Connected) {
                    return errorResponse("not_connected", "设备未连接")
                }
                startSending()
                okResponse(JSONObject().put("isSending", true))
            }

            "stop_output", "end_output", "disable_output" -> {
                stopSending()
                okResponse(JSONObject().put("isSending", false))
            }

            else -> errorResponse("unsupported_command", "不支持命令: ${command ?: "<null>"}")
        }
    }

    private fun parseOptionalJson(text: String?): JSONObject? {
        if (text.isNullOrBlank()) {
            return null
        }
        return try {
            JSONObject(text)
        } catch (_: JSONException) {
            null
        }
    }

    private fun handleWsMessage(message: String): String {
        val request = try {
            JSONObject(message)
        } catch (_: JSONException) {
            return errorResponse("invalid_json", "消息不是合法 JSON").toString()
        }

        val command = request.optString("command").ifBlank { null }
        val token = request.optString("token").ifBlank { null }
        val params = request.optJSONObject("params")
        val response = executeExternalCommand(token = token, command = command, params = params)
        request.optString("requestId").ifBlank { null }?.let {
            response.put("requestId", it)
        }
        return response.toString()
    }

    private fun startExternalWsServer() {
        if (externalWsServer != null) {
            return
        }
        try {
            val server = ExternalWebSocketServer(
                port = EXTERNAL_WS_PORT,
                onCommand = ::handleWsMessage,
                onLog = ::appendLog
            )
            externalWsServer = server
            server.start()
            appendLog("已开启 WS 外部调用 (端口 $EXTERNAL_WS_PORT)")
        } catch (e: Exception) {
            appendLog("WS 服务启动失败: ${e.message ?: e.javaClass.simpleName}")
            settingsStore.setExternalWsEnabled(false)
            _state.update { it.copy(externalWsEnabled = false) }
        }
    }

    private fun stopExternalWsServer() {
        val server = externalWsServer ?: return
        externalWsServer = null
        try {
            server.stop(300)
        } catch (_: Exception) {
        }
        appendLog("已关闭 WS 外部调用")
    }

    private fun writeBfSettings(reason: String) {
        val stateSnapshot = _state.value
        val command = V3ProtocolCodec.encodeBf(
            BfCommandInput(
                softLimitA = stateSnapshot.globalMaxA,
                softLimitB = stateSnapshot.globalMaxB,
                freqBalanceA = stateSnapshot.freqBalanceA,
                freqBalanceB = stateSnapshot.freqBalanceB,
                strengthBalanceA = stateSnapshot.strengthBalanceA,
                strengthBalanceB = stateSnapshot.strengthBalanceB
            )
        )
        if (stateSnapshot.connectionState is ConnectionState.Connected) {
            val ok = bleClient.write(command)
            appendLog(if (ok) "已下发 BF 设置($reason)" else "BF 写入失败($reason)")
        }
    }

    private fun okResponse(data: JSONObject = JSONObject()): JSONObject {
        return JSONObject().put("ok", true).put("data", data)
    }

    private fun errorResponse(code: String, message: String): JSONObject {
        return JSONObject()
            .put("ok", false)
            .put("error", code)
            .put("message", message)
    }

    private fun ConnectionState.toUiText(): String {
        return when (this) {
            ConnectionState.Disconnected -> "未连接"
            ConnectionState.Scanning -> "扫描中"
            is ConnectionState.Connecting -> "连接中(${deviceName ?: "unknown"})"
            is ConnectionState.Connected -> "已连接(${deviceName ?: "unknown"})"
            is ConnectionState.Failed -> "异常($reason)"
        }
    }

    private fun appendLog(log: String) {
        _state.update { it.copy(logs = (it.logs + log).takeLast(50)) }
    }

    private fun ByteArray.toHexString(): String = joinToString(separator = "") { "%02X".format(it) }

    override fun onCleared() {
        stopExternalWsServer()
        super.onCleared()
    }
}
