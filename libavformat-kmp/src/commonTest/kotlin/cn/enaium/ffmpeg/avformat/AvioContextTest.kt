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
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AvioContextTest {
    @Test
    fun customAvioMuxesAndDemuxesInMemory() {
        val output = mutableListOf<Byte>()
        AvioContext.create(
            bufferSize = 1024,
            write = true,
            writeCallback = AvioWriteCallback { data ->
                data.forEach { output.add(it) }
                data.size
            },
        ).use { avio ->
            AvCodecParameters.create().use { parameters ->
                parameters.codecId = AvCodecId.MPEG4
                parameters.codecType = AvMediaType.VIDEO
                parameters.width = 32
                parameters.height = 32
                parameters.format = AvPixelFormat.YUV420P

                AvFormatContext.createOutput("mpegts", avio).use { context ->
                    val stream = context.newStream()
                    stream.setCodecParameters(parameters)
                    stream.timeBase = AvRational(1, 90_000)
                    context.writeHeader()
                    AvPacket.create().use { packet ->
                        packet.setData(ByteArray(128) { 0x55 })
                        packet.streamIndex = stream.index
                        packet.pts = 0
                        packet.dts = 0
                        packet.duration = 3_000
                        context.writePacket(packet)
                    }
                    context.writeTrailer()
                    avio.flush()
                }
            }
        }

        val encoded = output.toByteArray()
        assertTrue(encoded.isNotEmpty(), "custom AVIO write callback received no bytes")

        var position = 0
        AvioContext.create(
            bufferSize = 1024,
            read = AvioReadCallback { buffer ->
                if (position >= encoded.size) {
                    AvError.EOF
                } else {
                    val count = minOf(buffer.size, encoded.size - position)
                    encoded.copyInto(buffer, 0, position, position + count)
                    position += count
                    count
                }
            },
            seek = AvioSeekCallback { offset, whence ->
                if ((whence and AvioSeekWhence.SIZE) != 0) {
                    encoded.size.toLong()
                } else {
                    val target = when (whence and 0xFFFF) {
                        AvioSeekWhence.SET -> offset
                        AvioSeekWhence.CUR -> position.toLong() + offset
                        AvioSeekWhence.END -> encoded.size.toLong() + offset
                        else -> -1L
                    }
                    if (target in 0..encoded.size) {
                        position = target.toInt()
                        target
                    } else {
                        -1L
                    }
                }
            },
        ).use { avio ->
            AvFormatContext.openInput(avio, "mpegts").use { input ->
                assertEquals("mpegts", input.formatName)
                assertTrue(input.streams.isNotEmpty())
            }
        }
    }
}
