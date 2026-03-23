package com.dglab.coyotev3.domain

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Scanning : ConnectionState
    data class Connecting(val deviceName: String?) : ConnectionState
    data class Connected(val deviceName: String?) : ConnectionState
    data class Failed(val reason: String) : ConnectionState
}
