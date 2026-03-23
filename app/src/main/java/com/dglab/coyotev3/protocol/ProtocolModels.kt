package com.dglab.coyotev3.protocol

data class ChannelFrame(
    val frequencies: IntArray,
    val strengths: IntArray
) {
    init {
        require(frequencies.size == 4) { "frequencies must contain 4 values" }
        require(strengths.size == 4) { "strengths must contain 4 values" }
    }
}

data class B0CommandInput(
    val sequence: Int,
    val strengthModeNibble: Int,
    val strengthA: Int,
    val strengthB: Int,
    val channelA: ChannelFrame,
    val channelB: ChannelFrame
)

data class BfCommandInput(
    val softLimitA: Int,
    val softLimitB: Int,
    val freqBalanceA: Int,
    val freqBalanceB: Int,
    val strengthBalanceA: Int,
    val strengthBalanceB: Int
)

data class B1Message(
    val sequence: Int,
    val strengthA: Int,
    val strengthB: Int
)
