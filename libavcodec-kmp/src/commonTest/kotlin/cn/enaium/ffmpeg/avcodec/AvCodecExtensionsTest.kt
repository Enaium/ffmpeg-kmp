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
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
        }
    }

    @Test
    fun parserAndNullBitstreamFilter() {
        val codec = AvCodec.decoder("mpeg4")
        assertNotNull(codec)
        AvCodecParser.create(codec).use { parser ->
            AvCodecContext.create(codec).use { context ->
                val output = parser.parse(ByteArray(64) { index -> if (index % 4 == 0) 0 else 1 }, context)
                assertTrue(output.size <= 128)
                parser.parse(ByteArray(0), context)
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
