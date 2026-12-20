/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avformat

import cn.enaium.ffmpeg.avcodec.AvCodecId
import cn.enaium.ffmpeg.avcodec.AvCodecParameters
import cn.enaium.ffmpeg.avcodec.AvMediaType
import cn.enaium.ffmpeg.avcodec.AvPacket
import cn.enaium.ffmpeg.avutil.AvError
import cn.enaium.ffmpeg.avutil.AvPixelFormat
import cn.enaium.ffmpeg.avutil.AvRational
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AvFormatExtensionsTest {
    @Test
    fun dynamicBufferAndRawAvio() {
        val payload = "ffmpeg-kmp-avio".encodeToByteArray()
        AvioContext.createDynamicBuffer().use { avio ->
            avio.write(ByteArray(0))
            avio.write(payload)
            avio.flush()
            assertContentEquals(payload, avio.finishDynamic())
        }
        AvioContext.createDynamicBuffer().use { avio ->
            assertTrue(avio.finishDynamic().isEmpty())
        }

        var position = 0
        AvioContext.create(
            bufferSize = 64,
            read = AvioReadCallback { buffer ->
                if (position >= payload.size) {
                    AvError.EOF
                } else {
                    val count = minOf(buffer.size, payload.size - position)
                    payload.copyInto(buffer, 0, position, position + count)
                    position += count
                    count
                }
            },
            seek = AvioSeekCallback { offset, whence ->
                when (whence) {
                    AvioSeekWhence.SET -> { position = offset.toInt(); offset }
                    AvioSeekWhence.CUR -> { position += offset.toInt(); position.toLong() }
                    AvioSeekWhence.END -> { position = payload.size + offset.toInt(); position.toLong() }
                    else -> -1L
                }
            },
        ).use { avio ->
            assertEquals(0, avio.read(ByteArray(0)))
            val buffer = ByteArray(payload.size)
            assertEquals(payload.size, avio.read(buffer))
            assertContentEquals(payload, buffer)
            assertEquals(payload.size.toLong(), avio.tell())
            assertEquals(0L, avio.seek(0))
            assertEquals(0L, avio.tell())
        }
    }

    @Test
    fun formatMetadataAndBestStream() {
        AvioContext.createDynamicBuffer().use { avio ->
            AvFormatContext.createOutput("mpegts", avio).use { output ->
                output.setMetadata("title", "ffmpeg-kmp")
                assertEquals("ffmpeg-kmp", output.metadata("title"))
                assertEquals("ffmpeg-kmp", output.metadata()["title"])
                output.setMetadata("comment", "temporary")
                assertEquals("temporary", output.metadata("comment"))
                output.setMetadata("comment", null)
                assertNull(output.metadata("comment"))

                AvCodecParameters.create().use { parameters ->
                    parameters.codecId = AvCodecId.MPEG4
                    parameters.codecType = AvMediaType.VIDEO
                    parameters.width = 32
                    parameters.height = 32
                    parameters.format = AvPixelFormat.YUV420P
                    val stream = output.newStream()
                    stream.setCodecParameters(parameters)
                    stream.timeBase = AvRational(1, 90_000)
                    stream.setMetadata("language", "eng")
                    assertEquals("eng", stream.metadata("language"))
                    stream.setMetadata("temporary", "value")
                    assertEquals("value", stream.metadata("temporary"))
                    stream.setMetadata("temporary", null)
                    assertNull(stream.metadata("temporary"))
                    output.writeHeader()
                    AvPacket.create().use { packet ->
                        packet.setData(ByteArray(64) { 0x55 })
                        packet.streamIndex = stream.index
                        packet.pts = 0
                        packet.dts = 0
                        packet.duration = 3_000
                        output.writeFrame(packet)
                    }
                    output.writeTrailer()
                }
            }
            val bytes = avio.finishDynamic()
            var position = 0
            AvioContext.create(
                read = AvioReadCallback { buffer ->
                    if (position >= bytes.size) AvError.EOF else {
                        val count = minOf(buffer.size, bytes.size - position)
                        bytes.copyInto(buffer, 0, position, position + count)
                        position += count
                        count
                    }
                },
            ).use { inputAvio ->
                AvFormatContext.openInput(inputAvio, "mpegts").use { input ->
                    input.findStreamInfo()
                    val stream = input.findBestStream(AvMediaType.VIDEO)
                    assertNotNull(stream)
                    assertEquals(0, stream.index)
                }
            }
        }
    }

    @Test
    fun closeInsideWriteCallbackIsRejected() {
        var avio: AvioContext? = null
        var rejected = false
        AvioContext.create(
            write = true,
            writeCallback = AvioWriteCallback { data ->
                try {
                    avio?.close()
                } catch (_: IllegalStateException) {
                    rejected = true
                }
                data.size
            },
        ).let { created ->
            avio = created
            created.use {
                it.write(ByteArray(16) { 1 })
                it.flush()
            }
        }
        assertTrue(rejected)
    }

    @Test
    fun networkLifecycle() {
        AvFormat.networkInit()
        AvFormat.networkDeinit()
    }
}
