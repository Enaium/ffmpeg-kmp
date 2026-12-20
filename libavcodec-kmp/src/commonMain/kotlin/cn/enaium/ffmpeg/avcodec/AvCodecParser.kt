/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avcodec

import cn.enaium.ffmpeg.avutil.AvError
import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.native.FFmpegNative

/** An `AVCodecParserContext`. */
public class AvCodecParser private constructor(handle: Long) : AutoCloseable {
    public var handle: Long = handle
        private set

    /**
     * Feeds [data] to `av_parser_parse2` and returns the parsed packet bytes.
     * [context] supplies codec parameters (including `codecId` and `extradata`).
     * Pass an empty array to flush buffered data.
     */
    public fun parse(
        data: ByteArray,
        context: AvCodecContext,
        outputCapacity: Int = maxOf(data.size + 64, 64),
    ): ByteArray {
        if (outputCapacity <= 0) throw IllegalArgumentException("outputCapacity must be positive")
        val out = ByteArray(outputCapacity)
        val result = FFmpegNative.parserParse(handle, context.handle, data, out)
        AvError.check(result, "av_parser_parse2")
        return if (result == out.size) out else out.copyOf(result)
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.parserClose(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(codecId: Int): AvCodecParser {
            val handle = FFmpegNative.parserInit(codecId)
            if (handle == 0L) {
                throw AvException("av_parser_init($codecId) failed", FFmpegNative.lastError())
            }
            return AvCodecParser(handle)
        }

        public fun create(codec: AvCodec): AvCodecParser = create(codec.id)
    }
}
