package com.dglab.coyotev3.protocol

data class WavePreset(
    val id: String,
    val label: String,
    val frames: List<ChannelFrame>
)

object WavePresets {
    val breathing = WavePreset(
        id = "breathing",
        label = "呼吸",
        frames = listOf(
            "0A0A0A0A00000000",
            "0A0A0A0A14141414",
            "0A0A0A0A28282828",
            "0A0A0A0A3C3C3C3C",
            "0A0A0A0A50505050",
            "0A0A0A0A64646464",
            "0A0A0A0A64646464",
            "0A0A0A0A64646464",
            "0A0A0A0A00000000",
            "0A0A0A0A00000000",
            "0A0A0A0A00000000",
            "0A0A0A0A00000000"
        ).map { parseFrame(it) }
    )

    val tide = WavePreset(
        id = "tide",
        label = "潮汐",
        frames = listOf(
            "0A0A0A0A00000000",
            "0B0B0B0B10101010",
            "0D0D0D0D21212121",
            "0E0E0E0E32323232",
            "1010101042424242",
            "1212121253535353",
            "1313131364646464",
            "151515155C5C5C5C",
            "1616161654545454",
            "181818184C4C4C4C",
            "1A1A1A1A44444444",
            "1A1A1A1A00000000",
            "1B1B1B1B10101010",
            "1D1D1D1D21212121",
            "1E1E1E1E32323232",
            "2020202042424242",
            "2222222253535353",
            "2323232364646464",
            "252525255C5C5C5C",
            "2626262654545454",
            "282828284C4C4C4C",
            "2A2A2A2A44444444",
            "0A0A0A0A00000000"
        ).map { parseFrame(it) }
    )

    val combo = WavePreset(
        id = "combo",
        label = "连击",
        frames = listOf(
            "0A0A0A0A64646464",
            "0A0A0A0A00000000",
            "0A0A0A0A64646464",
            "1A1A1A1A42424242",
            "0A0A0A0A21212121",
            "0A0A0A0A00000000",
            "0A0A0A0A00000000",
            "0A0A0A0A00000000"
        ).map { parseFrame(it) }
    )

    val all = listOf(breathing, tide, combo)

    private fun parseFrame(hex: String): ChannelFrame {
        require(hex.length == 16)
        val bytes = hex.chunked(2).map { it.toInt(16) }
        return ChannelFrame(
            frequencies = intArrayOf(bytes[0], bytes[1], bytes[2], bytes[3]),
            strengths = intArrayOf(bytes[4], bytes[5], bytes[6], bytes[7])
        )
    }
}
