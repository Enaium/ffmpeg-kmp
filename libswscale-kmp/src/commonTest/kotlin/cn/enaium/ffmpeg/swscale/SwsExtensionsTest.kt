/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.swscale

import cn.enaium.ffmpeg.avutil.AvFrame
import cn.enaium.ffmpeg.avutil.AvPixelFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SwsExtensionsTest {
    private fun makeSource(): AvFrame =
        AvFrame.video(64, 48, AvPixelFormat.YUV420P).also { frame ->
            frame.writePlane(0, ByteArray(frame.planeSize(0)) { 128.toByte() })
            frame.writePlane(1, ByteArray(frame.planeSize(1)) { 64.toByte() })
            frame.writePlane(2, ByteArray(frame.planeSize(2)) { 192.toByte() })
        }

    @Test
    fun rawScaleAndFormatQueries() {
        assertTrue(Sws.isSupportedInput(AvPixelFormat.YUV420P))
        assertTrue(Sws.isSupportedOutput(AvPixelFormat.RGBA))
        assertTrue(Sws.testFormat(AvPixelFormat.YUV420P))
        assertTrue(Sws.testColorspace(1))
        assertTrue(Sws.testPrimaries(1))
        assertTrue(Sws.testTransfer(1))

        makeSource().use { source ->
            AvFrame.video(32, 24, AvPixelFormat.RGB24).use { destination ->
                SwsContext.create(
                    64, 48, AvPixelFormat.YUV420P,
                    32, 24, AvPixelFormat.RGB24,
                ).use { scaler ->
                    assertTrue(scaler.colorspaceDetails().sourceRange >= 0)
                    val result = scaler.scaleRaw(destination, source)
                    assertTrue(result >= 0)
                    assertTrue(destination.copyPlane(0).any { it != 0.toByte() })
                }
            }
        }
    }

    @Test
    fun slicePipeline() {
        makeSource().use { source ->
            AvFrame.video(32, 24, AvPixelFormat.RGB24).use { destination ->
                SwsContext.create(
                    64, 48, AvPixelFormat.YUV420P,
                    32, 24, AvPixelFormat.RGB24,
                ).use { scaler ->
                    scaler.frameStart(destination, source)
                    val alignment = scaler.receiveSliceAlignment()
                    assertTrue(alignment > 0)
                    scaler.sendSlice(0, source.height)
                    var start = 0
                    while (start < destination.height) {
                        val height = minOf(alignment, destination.height - start)
                        scaler.receiveSlice(start, height)
                        start += height
                    }
                    scaler.frameEnd()
                }
            }
        }
    }
}
