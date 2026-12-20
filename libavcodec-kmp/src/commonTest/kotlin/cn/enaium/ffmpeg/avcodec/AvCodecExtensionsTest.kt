/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avcodec

import cn.enaium.ffmpeg.avcodec.AvMediaType
import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.avutil.AvFrame
import cn.enaium.ffmpeg.avutil.AvPixelFormat
import cn.enaium.ffmpeg.avutil.AvRational
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AvCodecExtensionsTest {
    @Test
    fun packetSideDataAndReferences() {
        AvPacket.create().use { source ->
            val payload = ByteArray(32) { it.toByte() }
            source.setData(payload)
            source.pts = 42
            source.setSideData(1, byteArrayOf(1, 2, 3, 4))
            assertContentEquals(byteArrayOf(1, 2, 3, 4), source.sideData(1))
            assertTrue(AvPacket.sideDataName(1)?.isNotEmpty() == true)

            source.clone().use { clone ->
                assertEquals(42, clone.pts)
                assertContentEquals(payload, clone.data())
                assertContentEquals(byteArrayOf(1, 2, 3, 4), clone.sideData(1))
            }

            AvPacket.create().use { destination ->
                source.ref(destination)
                assertContentEquals(payload, destination.data())
                assertContentEquals(byteArrayOf(1, 2, 3, 4), destination.sideData(1))
                destination.unref()
            }
            source.removeSideData(1)
            assertNull(source.sideData(1))
            assertFailsWith<AvException> { source.removeSideData(1) }

            source.setSideData(2, ByteArray(0))
            assertNotNull(source.sideData(2))
            assertTrue(source.sideData(2)!!.isEmpty())
            source.removeSideData(2)
        }

        AvPacket.create().use { empty ->
            empty.setData(ByteArray(0))
            assertEquals(0, empty.size)
            assertTrue(empty.data().isEmpty())
        }
    }

    @Test
    fun packetReferenceReusesDestination() {
        AvPacket.create().use { source ->
            source.setData(byteArrayOf(1, 2, 3))
            source.setSideData(1, byteArrayOf(4, 5))
            source.pts = 77
            AvPacket.create().use { destination ->
                destination.setData(byteArrayOf(9, 9))
                destination.setSideData(2, byteArrayOf(8))
                source.ref(destination)
                assertContentEquals(byteArrayOf(1, 2, 3), destination.data())
                assertContentEquals(byteArrayOf(4, 5), destination.sideData(1))
                assertNull(destination.sideData(2))

                destination.setData(byteArrayOf(7, 7))
                source.copyProps(destination)
                assertContentEquals(byteArrayOf(7, 7), destination.data())
                assertEquals(77, destination.pts)
                assertContentEquals(byteArrayOf(4, 5), destination.sideData(1))
            }
        }
    }

    @Test
    fun parserAndNullBitstreamFilter() {
        val codec = AvCodec.decoder("mpeg4")
        assertNotNull(codec)
        AvCodecParser.create(codec).use { parser ->
            AvCodecContext.create(codec).use { context ->
                val input = ByteArray(64) { index -> if (index % 4 == 0) 0 else 1 }
                val output = parser.parse(input, context)
                assertTrue(output.consumed in 0..input.size)
                assertTrue(output.data.size <= 128)
                val flushed = parser.parse(ByteArray(0), context)
                assertTrue(flushed.data.size <= 128)
            }
        }

        val filter = AvBitstreamFilter.find("null")
        assertNotNull(filter)
        assertEquals("null", filter.name)
        AvBSFContext.create(filter).use { bsf ->
            AvCodecParameters.create().use { parameters ->
                parameters.codecId = AvCodecId.MPEG4
                parameters.codecType = AvMediaType.VIDEO
                bsf.setCodecParameters(parameters)
            }
            bsf.init()
            AvPacket.create().use { packet ->
                packet.setData(ByteArray(8) { 1 })
                bsf.sendPacket(packet)
            }
            var output = bsf.receivePacket()
            var count = 0
            while (output != null) {
                count++
                assertTrue(output.size > 0)
                output.close()
                output = bsf.receivePacket()
            }
            assertEquals(1, count)
        }
    }

    @Test
    fun parserReturnsBufferedFrame() {
        val codec = AvCodec.decoder("mpeg4")
        val encoded = AvCodecContext.create(AvCodec.encoder("mpeg4")).use { context ->
            context.width = 32
            context.height = 32
            context.pixelFormat = AvPixelFormat.YUV420P
            context.timeBase = AvRational(1, 25)
            context.bitRate = 200_000
            context.gopSize = 10
            context.maxBFrames = 0
            context.open()
            AvFrame.video(32, 32, AvPixelFormat.YUV420P).use { frame ->
                frame.writePlane(0, ByteArray(frame.planeSize(0)) { 16 })
                frame.writePlane(1, ByteArray(frame.planeSize(1)) { 128.toByte() })
                frame.writePlane(2, ByteArray(frame.planeSize(2)) { 128.toByte() })
                context.sendFrame(frame)
            }
            val packet = context.receivePacket()
            assertNotNull(packet)
            packet.use { it.data() }
        }
        assertTrue(encoded.isNotEmpty())

        AvCodecParser.create(codec).use { parser ->
            AvCodecContext.create(codec).use { context ->
                val parsed = parser.parse(encoded, context)
                assertTrue(parsed.consumed > 0)
                val flushed = if (parsed.data.isEmpty()) parser.parse(ByteArray(0), context) else null
                assertTrue(parsed.data.isNotEmpty() || flushed?.data?.isNotEmpty() == true)
            }
        }
    }

    @Test
    fun codecOptions() {
        AvCodec.encoder("mpeg4").let { codec ->
            AvCodecContext.create(codec).use { context ->
                context.setOption("b", "100000")
                assertEquals("100000", context.option("b"))
                context.setOption("threads", 2L)
                assertEquals(2L, context.optionInt("threads"))
            }
        }
    }
}
