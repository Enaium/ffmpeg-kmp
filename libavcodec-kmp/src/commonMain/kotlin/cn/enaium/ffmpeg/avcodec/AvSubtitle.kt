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

/** `AVSubtitleType` values. */
public object AvSubtitleType {
    public const val NONE: Int = 0
    public const val BITMAP: Int = 1
    public const val TEXT: Int = 2
    public const val ASS: Int = 3
}

/** Immutable metadata snapshot of one `AVSubtitleRect`. */
public data class AvSubtitleRect(
    public val type: Int,
    public val x: Int,
    public val y: Int,
    public val w: Int,
    public val h: Int,
    public val flags: Int,
    public val nbColors: Int,
    public val text: String?,
    public val ass: String?,
)

/**
 * One decoded or to-be-encoded `AVSubtitle`.
 *
 * Use [decode] to obtain a subtitle from an opened decoder, or [create] and
 * [addRect] / [setRectText] / [setRectAss] to prepare one for an encoder.
 */
public class AvSubtitle private constructor(handle: Long) : AutoCloseable {
    private var handle: Long = handle

    public var format: Int
        get() = FFmpegNative.subtitleGetInt(handle, FIELD_FORMAT)
        set(value) = FFmpegNative.subtitleSetInt(handle, FIELD_FORMAT, value)
    public var startDisplayTime: Int
        get() = FFmpegNative.subtitleGetInt(handle, FIELD_START)
        set(value) = FFmpegNative.subtitleSetInt(handle, FIELD_START, value)
    public var endDisplayTime: Int
        get() = FFmpegNative.subtitleGetInt(handle, FIELD_END)
        set(value) = FFmpegNative.subtitleSetInt(handle, FIELD_END, value)
    public var pts: Long
        get() = FFmpegNative.subtitleGetPts(handle)
        set(value) = FFmpegNative.subtitleSetPts(handle, value)

    public val rectCount: Int get() = FFmpegNative.subtitleRectCount(handle)

    public val rects: List<AvSubtitleRect>
        get() = (0 until rectCount).map(::rect)

    public fun rect(index: Int): AvSubtitleRect {
        check(index in 0 until rectCount) { "Subtitle rect index out of bounds: $index" }
        return AvSubtitleRect(
            type = FFmpegNative.subtitleRectGetInt(handle, index, RECT_TYPE),
            x = FFmpegNative.subtitleRectGetInt(handle, index, RECT_X),
            y = FFmpegNative.subtitleRectGetInt(handle, index, RECT_Y),
            w = FFmpegNative.subtitleRectGetInt(handle, index, RECT_W),
            h = FFmpegNative.subtitleRectGetInt(handle, index, RECT_H),
            flags = FFmpegNative.subtitleRectGetInt(handle, index, RECT_FLAGS),
            nbColors = FFmpegNative.subtitleRectGetInt(handle, index, RECT_NB_COLORS),
            text = FFmpegNative.subtitleRectText(handle, index),
            ass = FFmpegNative.subtitleRectAss(handle, index),
        )
    }

    public fun rectLinesize(index: Int, plane: Int): Int =
        FFmpegNative.subtitleRectLinesize(handle, index, plane)

    /** Copies up to [size] bytes from one bitmap plane of a subtitle rect. */
    public fun copyRectData(index: Int, plane: Int, size: Int): ByteArray {
        require(size >= 0) { "size must not be negative" }
        val out = ByteArray(size)
        val copied = FFmpegNative.subtitleRectCopyData(handle, index, plane, out)
        if (copied < 0) throw AvException("subtitle rect data copy failed", copied)
        return if (copied == size) out else out.copyOf(copied)
    }

    /** Adds an empty `AVSubtitleRect`; returns its index. */
    public fun addRect(
        type: Int = AvSubtitleType.TEXT,
        x: Int = 0,
        y: Int = 0,
        w: Int = 0,
        h: Int = 0,
    ): Int {
        val index = FFmpegNative.subtitleAddRect(handle, type, x, y, w, h)
        if (index < 0) throw AvException("avsubtitle rect allocation failed", index)
        return index
    }

    public fun setRectText(index: Int, text: String?) {
        AvError.check(
            FFmpegNative.subtitleRectSetText(handle, index, text),
            "subtitle rect text",
        )
    }

    public fun setRectAss(index: Int, ass: String?) {
        AvError.check(
            FFmpegNative.subtitleRectSetAss(handle, index, ass),
            "subtitle rect ass",
        )
    }

    public fun clear() {
        check(handle != 0L) { "AvSubtitle is closed" }
        FFmpegNative.subtitleClear(handle)
    }

    /** Encodes this subtitle with an opened subtitle encoder. */
    public fun encode(context: AvCodecContext, capacity: Int = 64 * 1024): ByteArray {
        check(handle != 0L) { "AvSubtitle is closed" }
        require(capacity > 0) { "capacity must be positive" }
        val out = ByteArray(capacity)
        val written = FFmpegNative.subtitleEncode(context.handle, handle, out)
        if (written < 0) throw AvException("avcodec_encode_subtitle failed", written)
        return if (written == out.size) out else out.copyOf(written)
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.subtitleFree(handle)
            handle = 0L
        }
    }

    public companion object {
        private const val FIELD_FORMAT = 0
        private const val FIELD_START = 1
        private const val FIELD_END = 2
        private const val RECT_TYPE = 0
        private const val RECT_FLAGS = 1
        private const val RECT_X = 2
        private const val RECT_Y = 3
        private const val RECT_W = 4
        private const val RECT_H = 5
        private const val RECT_NB_COLORS = 6

        public fun create(): AvSubtitle {
            val handle = FFmpegNative.subtitleAlloc()
            if (handle == 0L) throw AvException("avsubtitle allocation failed")
            return AvSubtitle(handle)
        }

        /**
         * Decodes one subtitle with an opened subtitle decoder.
         * Returns `null` when the decoder consumed the packet without output.
         * Pass a null [packet] to flush delayed subtitles.
         */
        public fun decode(context: AvCodecContext, packet: AvPacket? = null): AvSubtitle? {
            val subtitle = create()
            val got = IntArray(1)
            val result = FFmpegNative.subtitleDecode(
                context.handle,
                packet?.handle ?: 0L,
                subtitle.handle,
                got,
            )
            if (result < 0) {
                subtitle.close()
                throw AvException("avcodec_decode_subtitle2 failed", result)
            }
            if (got[0] == 0) {
                subtitle.close()
                return null
            }
            return subtitle
        }
    }
}
