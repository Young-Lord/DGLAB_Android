package com.dglab.coyotev3.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class V3ProtocolCodecTest {
    @Test
    fun `encode B0 should match V3 README sample`() {
        val input = B0CommandInput(
            sequence = 0,
            strengthModeNibble = 0,
            strengthA = 0,
            strengthB = 0,
            channelA = ChannelFrame(
                frequencies = intArrayOf(10, 10, 10, 10),
                strengths = intArrayOf(0, 10, 20, 30)
            ),
            channelB = ChannelFrame(
                frequencies = intArrayOf(0, 0, 0, 0),
                strengths = intArrayOf(0, 0, 0, 101)
            )
        )

        val encoded = V3ProtocolCodec.encodeB0(input)
        val expected = "B00000000A0A0A0A000A141E0000000000000065".hexToByteArray()

        assertArrayEquals(expected, encoded)
    }

    @Test
    fun `encode BF should keep byte order as protocol defines`() {
        val input = BfCommandInput(
            softLimitA = 150,
            softLimitB = 30,
            freqBalanceA = 100,
            freqBalanceB = 120,
            strengthBalanceA = 90,
            strengthBalanceB = 80
        )

        val encoded = V3ProtocolCodec.encodeBf(input)
        val expected = "BF961E64785A50".hexToByteArray()

        assertArrayEquals(expected, encoded)
    }

    @Test
    fun `decode B1 should parse strength payload`() {
        val decoded = V3ProtocolCodec.decodeB1("B101190A".hexToByteArray())

        assertNotNull(decoded)
        assertEquals(1, decoded?.sequence)
        assertEquals(25, decoded?.strengthA)
        assertEquals(10, decoded?.strengthB)
    }

    @Test
    fun `decode B1 should return null for invalid payload`() {
        assertNull(V3ProtocolCodec.decodeB1("B0000000".hexToByteArray()))
        assertNull(V3ProtocolCodec.decodeB1(byteArrayOf(0xB1.toByte(), 0x01, 0x02)))
    }

    private fun String.hexToByteArray(): ByteArray {
        val clean = replace(" ", "")
        require(clean.length % 2 == 0)
        val result = ByteArray(clean.length / 2)
        for (i in clean.indices step 2) {
            result[i / 2] = clean.substring(i, i + 2).toInt(16).toByte()
        }
        return result
    }
}
