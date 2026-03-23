package com.dglab.coyotev3

import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dglab.coyotev3.ble.BlePermissions
import com.dglab.coyotev3.domain.BleDeviceItem
import com.dglab.coyotev3.domain.ConnectionState
import com.dglab.coyotev3.ui.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val state by viewModel.state.collectAsState()
            AppRoot(
                state = state,
                onRequestPermissionAndScan = {
                    viewModel.startScan()
                },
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
                onApplySoftLimit = viewModel::applySoftLimit,
                onPermissionResult = viewModel::onPermissionResult
            )
        }
    }
}

@Composable
private fun AppRoot(
    state: com.dglab.coyotev3.ui.MainUiState,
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
    onApplySoftLimit: (Int, Int) -> Unit,
    onPermissionResult: (Map<String, Boolean>) -> Unit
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

    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboardManager = LocalClipboardManager.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                onStopSending()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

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
            Text(
                text = "连接状态: ${state.connectionState.toUiText()}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(text = state.permissionSummary, style = MaterialTheme.typography.bodySmall)
            Text(text = "电量: ${state.batteryLevel?.let { "$it%" } ?: "--"}")
            Text(text = "强度 A/B: ${state.deviceStrengthA}/${state.deviceStrengthB}")
            Text(
                text = "最近通知: ${state.lastNotifyHex.ifBlank { "--" }}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(text = "发送状态: ${if (state.isSending) "运行中" else "已停止"}")

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (allPermissionsGranted) {
                        onRequestPermissionAndScan()
                    } else {
                        permissionLauncher.launch(BlePermissions.requiredPermissions())
                    }
                }) {
                    Text("开始扫描")
                }
                Button(onClick = onStopScan) {
                    Text("停止扫描")
                }
                Button(onClick = onDisconnect) {
                    Text("断开连接")
                }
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
            Text("软上限 A/B: ${state.softLimitA}/${state.softLimitB}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onApplySoftLimit(80, 80) }) { Text("80") }
                Button(onClick = { onApplySoftLimit(120, 120) }) { Text("120") }
                Button(onClick = { onApplySoftLimit(160, 160) }) { Text("160") }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("设备列表", style = MaterialTheme.typography.titleMedium)
            DeviceList(devices = state.devices, onConnect = onConnect)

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
private fun DeviceList(devices: List<BleDeviceItem>, onConnect: (String) -> Unit) {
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConnect(device.address) }
                        .padding(12.dp)
                ) {
                    Text(text = device.name, style = MaterialTheme.typography.bodyLarge)
                    Text(text = device.address, style = MaterialTheme.typography.bodySmall)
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
