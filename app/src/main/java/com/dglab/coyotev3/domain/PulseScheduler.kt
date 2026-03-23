package com.dglab.coyotev3.domain

import com.dglab.coyotev3.protocol.B0CommandInput
import com.dglab.coyotev3.protocol.B1Message
import com.dglab.coyotev3.protocol.ChannelFrame
import com.dglab.coyotev3.protocol.V3ProtocolCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PulseScheduler(
    private val sendB0: (ByteArray) -> Boolean
) {
    private var sendJob: Job? = null
    private var pendingDeltaA: Int = 0
    private var pendingDeltaB: Int = 0
    private var inputAllowed: Boolean = true
    private var waitingSequence: Int = 0
    private var sequenceCounter: Int = 0
    private var forceZero: Boolean = false
    private var frameIndex: Int = 0

    private var channelAFrames: List<ChannelFrame> = listOf(defaultFrame())
    private var channelBFrames: List<ChannelFrame> = listOf(mutedFrame())

    fun start(scope: CoroutineScope) {
        if (sendJob?.isActive == true) return
        sendJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                sendB0(buildNextPacket())
                delay(100)
            }
        }
    }

    fun stop() {
        sendJob?.cancel()
        sendJob = null
    }

    fun adjustStrength(deltaA: Int = 0, deltaB: Int = 0) {
        pendingDeltaA += deltaA
        pendingDeltaB += deltaB
    }

    fun emergencyStop() {
        pendingDeltaA = 0
        pendingDeltaB = 0
        forceZero = true
    }

    fun setWaveFrames(channelA: List<ChannelFrame>, channelB: List<ChannelFrame>) {
        if (channelA.isNotEmpty()) {
            channelAFrames = channelA
        }
        if (channelB.isNotEmpty()) {
            channelBFrames = channelB
        }
        frameIndex = 0
    }

    fun onB1(message: B1Message) {
        if (message.sequence == waitingSequence && waitingSequence != 0) {
            inputAllowed = true
            waitingSequence = 0
        }
    }

    private fun buildNextPacket(): ByteArray {
        val seq: Int
        val modeNibble: Int
        val strengthA: Int
        val strengthB: Int

        if (forceZero && inputAllowed) {
            seq = nextSequence()
            modeNibble = (MODE_ABSOLUTE shl 2) or MODE_ABSOLUTE
            strengthA = 0
            strengthB = 0
            waitingSequence = seq
            inputAllowed = false
            forceZero = false
        } else if (inputAllowed && (pendingDeltaA != 0 || pendingDeltaB != 0)) {
            val modeA = deltaToMode(pendingDeltaA)
            val modeB = deltaToMode(pendingDeltaB)
            seq = nextSequence()
            modeNibble = (modeA shl 2) or modeB
            strengthA = kotlin.math.abs(pendingDeltaA).coerceIn(0, 200)
            strengthB = kotlin.math.abs(pendingDeltaB).coerceIn(0, 200)
            pendingDeltaA = 0
            pendingDeltaB = 0
            waitingSequence = seq
            inputAllowed = false
        } else {
            seq = 0
            modeNibble = 0
            strengthA = 0
            strengthB = 0
        }

        val aFrame = channelAFrames[frameIndex % channelAFrames.size]
        val bFrame = channelBFrames[frameIndex % channelBFrames.size]
        frameIndex += 1

        val input = B0CommandInput(
            sequence = seq,
            strengthModeNibble = modeNibble,
            strengthA = strengthA,
            strengthB = strengthB,
            channelA = aFrame,
            channelB = bFrame
        )
        return V3ProtocolCodec.encodeB0(input)
    }

    private fun nextSequence(): Int {
        sequenceCounter = (sequenceCounter % 15) + 1
        return sequenceCounter
    }

    private fun deltaToMode(delta: Int): Int {
        return when {
            delta > 0 -> MODE_ADD
            delta < 0 -> MODE_SUB
            else -> MODE_NONE
        }
    }

    private companion object {
        const val MODE_NONE = 0b00
        const val MODE_ADD = 0b01
        const val MODE_SUB = 0b10
        const val MODE_ABSOLUTE = 0b11

        fun defaultFrame() = ChannelFrame(
            frequencies = intArrayOf(10, 10, 10, 10),
            strengths = intArrayOf(0, 10, 20, 30)
        )

        fun mutedFrame() = ChannelFrame(
            frequencies = intArrayOf(0, 0, 0, 0),
            strengths = intArrayOf(0, 0, 0, 101)
        )
    }
}
