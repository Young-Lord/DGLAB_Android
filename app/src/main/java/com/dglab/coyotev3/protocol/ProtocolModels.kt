package com.dglab.coyotev3.protocol

data class ChannelFrame(
    val frequencies: List<Int>,
    val strengths: List<Int>
)

data class B0CommandInput(
    val sequence: Int,
    val strengthModeNibble: Int,
    val strengthA: Int,
    val strengthB: Int,
    val channelA: ChannelFrame,
    val channelB: ChannelFrame
)
