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

/** One `av_parser_parse2` call: parsed bytes plus input bytes consumed. */
public data class AvParserResult(
    public val data: ByteArray,
    public val consumed: Int,
)

/** An `AVCodecParserContext`. */
public class AvCodecParser private constructor(handle: Long) : AutoCloseable {
    public var handle: Long = handle
        private set

    /**
     * Feeds [data] to `av_parser_parse2` and returns the parsed bytes together
     * with [AvParserResult.consumed], the number of input bytes consumed.
     * Advance through multi-frame chunks by feeding the unconsumed suffix again.
     * [context] supplies codec parameters (including `codecId` and `extradata`).
     * Pass an empty array to flush buffered data.
     *
     * [outputCapacity] must be large enough for one parsed packet (including
     * frames buffered from earlier calls). Passing too small a capacity fails
     * with `ENOSPC` after the parser has advanced, so recreate the parser if
     * that happens.
     */
    public fun parse(
        data: ByteArray,
        context: AvCodecContext,
        outputCapacity: Int = maxOf(data.size + 4096, 64 * 1024),
    ): AvParserResult {
        if (outputCapacity <= 0) throw IllegalArgumentException("outputCapacity must be positive")
        val out = ByteArray(outputCapacity)
        val consumed = IntArray(1)
        val result = FFmpegNative.parserParse(handle, context.handle, data, out, consumed)
        AvError.check(result, "av_parser_parse2")
        val parsed = if (result == out.size) out else out.copyOf(result)
        return AvParserResult(parsed, consumed[0])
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
