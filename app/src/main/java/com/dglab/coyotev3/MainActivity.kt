package com.dglab.coyotev3

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dglab.coyotev3.ble.BlePermissions
import com.dglab.coyotev3.control.ACTION_SET_OUTPUT_ENABLED
import com.dglab.coyotev3.control.EXTRA_OUTPUT_ENABLED
import com.dglab.coyotev3.domain.BleDeviceItem
import com.dglab.coyotev3.domain.ConnectionState
import com.dglab.coyotev3.ui.MainPage
import com.dglab.coyotev3.ui.MainUiState
import com.dglab.coyotev3.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val outputControlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_SET_OUTPUT_ENABLED) {
                return
            }
            val enabled = intent.getBooleanExtra(EXTRA_OUTPUT_ENABLED, false)
            viewModel.setOutputEnabled(enabled)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(
            this,
            outputControlReceiver,
            IntentFilter(ACTION_SET_OUTPUT_ENABLED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        viewModel.handleExternalIntent(intent)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsState()
            AppRoot(
                state = state,
                onSetMainPage = viewModel::setMainPage,
                onRequestPermissionAndScan = viewModel::startScan,
                onStopScan = viewModel::stopScan,
                onConnect = viewModel::connect,
                onDisconnect = viewModel::disconnect,
                onStartSending = viewModel::startSending,
                onStopSending = viewModel::stopSending,
                onIncrementA = viewModel::incrementA,
                onDecrementA = viewModel::decrementA,
                onIncrementB = viewModel::incrementB,
                onDecrementB = viewModel::decrementB,
                onEmergencyStop = viewModel::emergencyStop,
                onSelectPreset = viewModel::selectPreset,
                onToggleFavorite = viewModel::toggleFavorite,
                onSetAutoStartEnabled = viewModel::setAutoStartEnabled,
                onPermissionResult = viewModel::onPermissionResult,
                onSetExternalIntentEnabled = viewModel::setExternalIntentEnabled,
                onSetExternalWsEnabled = viewModel::setExternalWsEnabled,
                onGenerateToken = viewModel::generateExternalToken,
                onDeleteToken = viewModel::deleteExternalToken,
                onSetGlobalMax = viewModel::setGlobalMax,
                onSetFreqBalance = viewModel::setFreqBalance,
                onSetStrengthBalance = viewModel::setStrengthBalance
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleExternalIntent(intent)
    }

    override fun onDestroy() {
        unregisterReceiver(outputControlReceiver)
        super.onDestroy()
    }
}

@Composable
private fun AppRoot(
    state: MainUiState,
    onSetMainPage: (MainPage) -> Unit,
    onRequestPermissionAndScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onStartSending: () -> Unit,
    onStopSending: () -> Unit,
    onIncrementA: () -> Unit,
    onDecrementA: () -> Unit,
    onIncrementB: () -> Unit,
    onDecrementB: () -> Unit,
    onEmergencyStop: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetAutoStartEnabled: (Boolean) -> Unit,
    onPermissionResult: (Map<String, Boolean>) -> Unit,
    onSetExternalIntentEnabled: (Boolean) -> Unit,
    onSetExternalWsEnabled: (Boolean) -> Unit,
    onGenerateToken: () -> Unit,
    onDeleteToken: () -> Unit,
    onSetGlobalMax: (Int, Int) -> Unit,
    onSetFreqBalance: (Int, Int) -> Unit,
    onSetStrengthBalance: (Int, Int) -> Unit
) {
    var allPermissionsGranted by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        onPermissionResult(result)
        allPermissionsGranted = result.values.all { it }
        if (allPermissionsGranted) {
            onRequestPermissionAndScan()
        }
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(BlePermissions.requiredPermissions())
    }

    val clipboardManager = LocalClipboardManager.current

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.Start
        ) {
            Text(text = "Coyote V3 BLE Controller", style = MaterialTheme.typography.headlineSmall)
            Text(text = state.statusMessage, modifier = Modifier.padding(top = 8.dp))
            Text(text = "连接状态: ${state.connectionState.toUiText()}")
            Text(text = "电量: ${state.batteryLevel?.let { "$it%" } ?: "--"}")
            Text(text = "强度 A/B: ${state.deviceStrengthA}/${state.deviceStrengthB}")
            Text(text = "发送状态: ${if (state.isSending) "运行中" else "已停止"}")
            Text(text = state.permissionSummary, style = MaterialTheme.typography.bodySmall)

            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSetMainPage(MainPage.Control) }) { Text("控制") }
                Button(onClick = { onSetMainPage(MainPage.External) }) { Text("外部调用") }
            }

            Spacer(modifier = Modifier.height(12.dp))
            if (state.mainPage == MainPage.Control) {
                ControlPage(
                    state = state,
                    onRequestPermissionAndScan = {
                        if (allPermissionsGranted) {
                            onRequestPermissionAndScan()
                        } else {
                            permissionLauncher.launch(BlePermissions.requiredPermissions())
                        }
                    },
                    onStopScan = onStopScan,
                    onConnect = onConnect,
                    onDisconnect = onDisconnect,
                    onStartSending = onStartSending,
                    onStopSending = onStopSending,
                    onIncrementA = onIncrementA,
                    onDecrementA = onDecrementA,
                    onIncrementB = onIncrementB,
                    onDecrementB = onDecrementB,
                    onEmergencyStop = onEmergencyStop,
                    onSelectPreset = onSelectPreset,
                    onToggleFavorite = onToggleFavorite,
                    onSetAutoStartEnabled = onSetAutoStartEnabled
                )
            } else {
                ExternalPage(
                    state = state,
                    onSetExternalIntentEnabled = onSetExternalIntentEnabled,
                    onSetExternalWsEnabled = onSetExternalWsEnabled,
                    onGenerateToken = onGenerateToken,
                    onDeleteToken = onDeleteToken,
                    onSetGlobalMax = onSetGlobalMax,
                    onSetFreqBalance = onSetFreqBalance,
                    onSetStrengthBalance = onSetStrengthBalance
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("日志", style = MaterialTheme.typography.titleMedium)
                Button(onClick = {
                    clipboardManager.setText(AnnotatedString(state.logs.joinToString("\n")))
                }) {
                    Text("复制日志")
                }
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                LazyColumn(modifier = Modifier.height(180.dp).padding(12.dp)) {
                    items(state.logs.takeLast(20)) { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlPage(
    state: MainUiState,
    onRequestPermissionAndScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onStartSending: () -> Unit,
    onStopSending: () -> Unit,
    onIncrementA: () -> Unit,
    onDecrementA: () -> Unit,
    onIncrementB: () -> Unit,
    onDecrementB: () -> Unit,
    onEmergencyStop: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onSetAutoStartEnabled: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("开机自启动")
        Switch(
            checked = state.autoStartEnabled,
            onCheckedChange = onSetAutoStartEnabled
        )
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onRequestPermissionAndScan) {
            Text("开始扫描")
        }
        Button(onClick = onStopScan) { Text("停止扫描") }
        Button(onClick = onDisconnect) { Text("断开连接") }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onStartSending) { Text("开始发送") }
        Button(onClick = onStopSending) { Text("停止发送") }
        Button(onClick = onEmergencyStop) { Text("紧急停止") }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onIncrementA) { Text("A+") }
        Button(onClick = onDecrementA) { Text("A-") }
        Button(onClick = onIncrementB) { Text("B+") }
        Button(onClick = onDecrementB) { Text("B-") }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text("波形选择", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.presets.forEach { preset ->
            Button(onClick = { onSelectPreset(preset.id) }) {
                Text(if (state.selectedPresetId == preset.id) "${preset.label}*" else preset.label)
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text("设备列表", style = MaterialTheme.typography.titleMedium)
    DeviceList(
        devices = state.devices,
        favoriteAddresses = state.favoriteDeviceAddresses,
        onConnect = onConnect,
        onToggleFavorite = onToggleFavorite
    )
}

@Composable
private fun ExternalPage(
    state: MainUiState,
    onSetExternalIntentEnabled: (Boolean) -> Unit,
    onSetExternalWsEnabled: (Boolean) -> Unit,
    onGenerateToken: () -> Unit,
    onDeleteToken: () -> Unit,
    onSetGlobalMax: (Int, Int) -> Unit,
    onSetFreqBalance: (Int, Int) -> Unit,
    onSetStrengthBalance: (Int, Int) -> Unit
) {
    var maxA by remember(state.globalMaxA) { mutableStateOf(state.globalMaxA.toString()) }
    var maxB by remember(state.globalMaxB) { mutableStateOf(state.globalMaxB.toString()) }
    var freqA by remember(state.freqBalanceA) { mutableStateOf(state.freqBalanceA.toString()) }
    var freqB by remember(state.freqBalanceB) { mutableStateOf(state.freqBalanceB.toString()) }
    var strengthA by remember(state.strengthBalanceA) { mutableStateOf(state.strengthBalanceA.toString()) }
    var strengthB by remember(state.strengthBalanceB) { mutableStateOf(state.strengthBalanceB.toString()) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Intent 开关")
        Switch(checked = state.externalIntentEnabled, onCheckedChange = onSetExternalIntentEnabled)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("WebSocket 开关")
        Switch(checked = state.externalWsEnabled, onCheckedChange = onSetExternalWsEnabled)
    }
    Text("WS 地址: ws://0.0.0.0:17327", style = MaterialTheme.typography.bodySmall)

    Spacer(modifier = Modifier.height(8.dp))
    Text("Token: ${state.externalToken ?: "<未设置>"}", style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onGenerateToken) { Text("随机生成") }
        Button(onClick = onDeleteToken) { Text("删除") }
    }

    Spacer(modifier = Modifier.height(12.dp))
    Text("全局最大值 (0-200)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = maxA, onValueChange = { maxA = it }, label = { Text("A") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = maxB, onValueChange = { maxB = it }, label = { Text("B") }, modifier = Modifier.weight(1f))
        Button(onClick = {
            val a = maxA.toIntOrNull() ?: state.globalMaxA
            val b = maxB.toIntOrNull() ?: state.globalMaxB
            onSetGlobalMax(a, b)
        }) { Text("保存") }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text("频率平衡 (默认 160)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = freqA, onValueChange = { freqA = it }, label = { Text("A") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = freqB, onValueChange = { freqB = it }, label = { Text("B") }, modifier = Modifier.weight(1f))
        Button(onClick = {
            val a = freqA.toIntOrNull() ?: state.freqBalanceA
            val b = freqB.toIntOrNull() ?: state.freqBalanceB
            onSetFreqBalance(a, b)
        }) { Text("保存") }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text("强度平衡 (默认 0)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = strengthA, onValueChange = { strengthA = it }, label = { Text("A") }, modifier = Modifier.weight(1f))
        OutlinedTextField(value = strengthB, onValueChange = { strengthB = it }, label = { Text("B") }, modifier = Modifier.weight(1f))
        Button(onClick = {
            val a = strengthA.toIntOrNull() ?: state.strengthBalanceA
            val b = strengthB.toIntOrNull() ?: state.strengthBalanceB
            onSetStrengthBalance(a, b)
        }) { Text("保存") }
    }
}

@Composable
private fun DeviceList(
    devices: List<BleDeviceItem>,
    favoriteAddresses: Set<String>,
    onConnect: (String) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    if (devices.isEmpty()) {
        Text("暂无设备", style = MaterialTheme.typography.bodySmall)
        return
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        LazyColumn(modifier = Modifier.height(200.dp)) {
            items(devices) { device ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onConnect(device.address) }
                    ) {
                        Text(text = device.name, style = MaterialTheme.typography.bodyLarge)
                        Text(text = device.address, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { onToggleFavorite(device.address) }) {
                        Text(if (favoriteAddresses.contains(device.address)) "取消星标" else "星标")
                    }
                }
                HorizontalDivider()
            }
        }
    }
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
