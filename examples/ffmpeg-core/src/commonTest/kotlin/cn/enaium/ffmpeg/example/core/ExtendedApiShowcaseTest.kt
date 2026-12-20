/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.example.core

import kotlin.test.Test
import kotlin.test.assertTrue

class ExtendedApiShowcaseTest {
    @Test
    fun runsEveryExtendedBindingExample() {
        val output = StringBuilder()
        ExtendedApiShowcase.run { line -> output.appendLine(line) }
        val text = output.toString()
        listOf(
            "AvBufferRef",
            "AvChannelLayout",
            "AvPacket",
            "AvBSFContext",
            "AvCodecParser",
            "AvioContext",
            "AvFormatContext",
            "AvFilterGraph",
            "SwsContext",
            "SwrContext",
            "AvDevice",
        ).forEach { marker ->
            assertTrue(marker in text, "showcase output is missing $marker:\n$text")
        }
    }
}
