/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avutil

import cn.enaium.ffmpeg.native.FFmpegNative

/** An owned `AVChannelLayout`. */
public class AvChannelLayout private constructor(handle: Long) : AutoCloseable {
    public var handle: Long = handle
        private set

    public val channels: Int get() = FFmpegNative.channelLayoutChannels(handle)
    public val isValid: Boolean get() = FFmpegNative.channelLayoutIsValid(handle)

    public fun describe(): String = FFmpegNative.channelLayoutDescribe(handle).orEmpty()

    public fun copy(): AvChannelLayout {
        val clone = FFmpegNative.channelLayoutClone(handle)
        if (clone == 0L) throw AvException("av_channel_layout_copy failed", FFmpegNative.lastError())
        return AvChannelLayout(clone)
    }

    public fun compare(other: AvChannelLayout): Int =
        FFmpegNative.channelLayoutCompare(handle, other.handle)

    public fun channelAt(index: Int): Int = FFmpegNative.channelLayoutChannelAt(handle, index)
    public fun indexOf(channel: Int): Int = FFmpegNative.channelLayoutIndexOf(handle, channel)

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.channelLayoutFree(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun default(channels: Int): AvChannelLayout {
            val handle = FFmpegNative.channelLayoutCreate()
            if (handle == 0L) throw AvException("av_channel_layout_create failed")
            val result = FFmpegNative.channelLayoutDefault(handle, channels)
            if (result < 0) {
                FFmpegNative.channelLayoutFree(handle)
                throw AvException("av_channel_layout_default($channels) failed", result)
            }
            return AvChannelLayout(handle)
        }

        /** Wraps an FFmpeg-allocated layout handle; the returned object owns it. */
        public fun adopt(handle: Long): AvChannelLayout = AvChannelLayout(handle)

        public fun fromString(value: String): AvChannelLayout {
            val handle = FFmpegNative.channelLayoutCreate()
            if (handle == 0L) throw AvException("av_channel_layout_create failed")
            val result = FFmpegNative.channelLayoutFromString(handle, value)
            if (result < 0) {
                FFmpegNative.channelLayoutFree(handle)
                throw AvException("av_channel_layout_from_string('$value') failed", result)
            }
            return AvChannelLayout(handle)
        }
    }
}
