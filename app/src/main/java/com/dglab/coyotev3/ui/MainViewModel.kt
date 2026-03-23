package com.dglab.coyotev3.ui

import androidx.lifecycle.ViewModel
import com.dglab.coyotev3.domain.ConnectionState

data class MainUiState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val statusMessage: String = "基础架构已就绪，下一步实现 BLE 扫描与连接。"
)

class MainViewModel : ViewModel() {
    val state: MainUiState = MainUiState()
}
