package com.dglab.coyotev3.protocol

object V3ProtocolCodec {
    private const val B0_HEAD = 0xB0
    private const val BF_HEAD = 0xBF
    private const val B1_HEAD = 0xB1

    fun encodeBf(input: BfCommandInput): ByteArray {
        return byteArrayOf(
            BF_HEAD.toByte(),
            input.softLimitA.toByte(),
            input.softLimitB.toByte(),
            input.freqBalanceA.toByte(),
            input.freqBalanceB.toByte(),
            input.strengthBalanceA.toByte(),
            input.strengthBalanceB.toByte()
        )
    }

    fun encodeB0(input: B0CommandInput): ByteArray {
        val result = ByteArray(20)
        result[0] = B0_HEAD.toByte()
        result[1] = (((input.sequence and 0x0F) shl 4) or (input.strengthModeNibble and 0x0F)).toByte()
        result[2] = input.strengthA.toByte()
        result[3] = input.strengthB.toByte()

        put(result, start = 4, values = input.channelA.frequencies)
        put(result, start = 8, values = input.channelA.strengths)
        put(result, start = 12, values = input.channelB.frequencies)
        put(result, start = 16, values = input.channelB.strengths)

        return result
    }

    fun decodeB1(payload: ByteArray): B1Message? {
        if (payload.size < 4) return null
        if (payload[0].toUByte().toInt() != B1_HEAD) return null
        return B1Message(
            sequence = payload[1].toUByte().toInt(),
            strengthA = payload[2].toUByte().toInt(),
            strengthB = payload[3].toUByte().toInt()
        )
    }

    fun ByteArray.toHexString(): String = joinToString(separator = "") { "%02X".format(it) }

    private fun put(target: ByteArray, start: Int, values: IntArray) {
        values.forEachIndexed { index, value ->
            target[start + index] = value.toByte()
        }
    }
}
