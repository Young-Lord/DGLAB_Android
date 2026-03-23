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
    private var globalMaxA: Int = 120
    private var globalMaxB: Int = 120
    private var lastStrengthA: Int = 0
    private var lastStrengthB: Int = 0
    private var pendingAbsoluteA: Int? = null
    private var pendingAbsoluteB: Int? = null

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

    fun setStrengthAbsolute(strengthA: Int? = null, strengthB: Int? = null) {
        strengthA?.let { pendingAbsoluteA = it.coerceIn(0, globalMaxA) }
        strengthB?.let { pendingAbsoluteB = it.coerceIn(0, globalMaxB) }
    }

    fun setGlobalMax(maxA: Int, maxB: Int) {
        globalMaxA = maxA.coerceIn(0, 200)
        globalMaxB = maxB.coerceIn(0, 200)
        pendingAbsoluteA = pendingAbsoluteA?.coerceIn(0, globalMaxA)
        pendingAbsoluteB = pendingAbsoluteB?.coerceIn(0, globalMaxB)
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
        lastStrengthA = message.strengthA
        lastStrengthB = message.strengthB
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
        } else if (inputAllowed && (pendingAbsoluteA != null || pendingAbsoluteB != null)) {
            seq = nextSequence()
            modeNibble = (MODE_ABSOLUTE shl 2) or MODE_ABSOLUTE
            strengthA = (pendingAbsoluteA ?: lastStrengthA).coerceIn(0, globalMaxA)
            strengthB = (pendingAbsoluteB ?: lastStrengthB).coerceIn(0, globalMaxB)
            pendingAbsoluteA = null
            pendingAbsoluteB = null
            waitingSequence = seq
            inputAllowed = false
        } else if (inputAllowed && (pendingDeltaA != 0 || pendingDeltaB != 0)) {
            val modeA = deltaToMode(pendingDeltaA)
            val modeB = deltaToMode(pendingDeltaB)
            val requestedA = kotlin.math.abs(pendingDeltaA).coerceIn(0, 200)
            val requestedB = kotlin.math.abs(pendingDeltaB).coerceIn(0, 200)
            val allowedA = when {
                pendingDeltaA > 0 -> (globalMaxA - lastStrengthA).coerceAtLeast(0)
                pendingDeltaA < 0 -> lastStrengthA.coerceAtLeast(0)
                else -> 0
            }
            val allowedB = when {
                pendingDeltaB > 0 -> (globalMaxB - lastStrengthB).coerceAtLeast(0)
                pendingDeltaB < 0 -> lastStrengthB.coerceAtLeast(0)
                else -> 0
            }
            val finalStrengthA = requestedA.coerceAtMost(allowedA)
            val finalStrengthB = requestedB.coerceAtMost(allowedB)
            val finalModeA = if (finalStrengthA == 0) MODE_NONE else modeA
            val finalModeB = if (finalStrengthB == 0) MODE_NONE else modeB
            seq = nextSequence()
            modeNibble = (finalModeA shl 2) or finalModeB
            strengthA = finalStrengthA
            strengthB = finalStrengthB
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

        val aFrame = clampFrame(channelAFrames[frameIndex % channelAFrames.size], globalMaxA)
        val bFrame = clampFrame(channelBFrames[frameIndex % channelBFrames.size], globalMaxB)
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

    private fun clampFrame(frame: ChannelFrame, maxStrength: Int): ChannelFrame {
        return ChannelFrame(
            frequencies = frame.frequencies.copyOf(),
            strengths = frame.strengths.map { it.coerceIn(0, maxStrength) }.toIntArray()
        )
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
