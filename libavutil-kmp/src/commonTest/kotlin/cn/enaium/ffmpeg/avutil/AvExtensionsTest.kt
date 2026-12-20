/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avutil

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AvExtensionsTest {
    @Test
    fun bufferRefIsReferenceCounted() {
        AvBufferRef.alloc(0).use { empty ->
            assertEquals(0, empty.size)
            assertTrue(empty.readBytes().isEmpty())
            assertEquals(0, empty.writeBytes(ByteArray(0)))
        }

        val originalBytes = ByteArray(16) { (it + 1).toByte() }
        val replacement = ByteArray(16) { (it + 32).toByte() }
        AvBufferRef.alloc(originalBytes.size).use { original ->
            assertTrue(original.isWritable)
            assertEquals(originalBytes.size, original.writeBytes(originalBytes))
            assertContentEquals(originalBytes, original.readBytes())

            original.ref().use { shared ->
                shared.makeWritable()
                shared.writeBytes(replacement)
                assertContentEquals(replacement, shared.readBytes())
            }
            assertContentEquals(originalBytes, original.readBytes())
        }
    }

    @Test
    fun channelLayouts() {
        AvChannelLayout.fromString("stereo").use { layout ->
            assertTrue(layout.isValid)
            assertEquals(2, layout.channels)
            assertEquals("stereo", layout.describe())
            layout.copy().use { copy ->
                assertEquals(0, layout.compare(copy))
                assertEquals(0, layout.indexOf(layout.channelAt(0)))
            }
        }
        AvChannelLayout.default(6).use { layout ->
            assertEquals(6, layout.channels)
            assertTrue(layout.describe().isNotEmpty())
        }
    }

    @Test
    fun imageAndSampleHelpers() {
        assertTrue(AvImage.isValidSize(32, 32))
        assertFalse(AvImage.isValidSize(0, 0))
        assertEquals(32 * 32 * 3 / 2, AvImage.bufferSize(AvPixelFormat.YUV420P, 32, 32))
        assertTrue(AvImage.linesize(AvPixelFormat.RGBA, 7) >= 28)
        assertEquals(24, AvImage.bitsPerPixel(AvPixelFormat.RGB24))

        assertEquals(4096, AvSamples.bufferSize(2, 1024, AvSampleFormat.S16))
        assertTrue(AvSamples.isPlanar(AvSampleFormat.FLTP))
        assertFalse(AvSamples.isPlanar(AvSampleFormat.S16))
        assertEquals(AvSampleFormat.FLT, AvSamples.packedFormat(AvSampleFormat.FLTP))
        assertEquals(AvSampleFormat.S16P, AvSamples.planarFormat(AvSampleFormat.S16))
    }
}
