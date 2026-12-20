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

/** A reference-counted `AVBufferRef`. */
public class AvBufferRef private constructor(handle: Long) : AutoCloseable {
    public var handle: Long = handle
        private set

    public val size: Int get() = FFmpegNative.bufferSize(handle)
    public val isWritable: Boolean get() = FFmpegNative.bufferIsWritable(handle)

    public fun readBytes(): ByteArray {
        check(handle != 0L) { "AvBufferRef is closed" }
        val out = ByteArray(size)
        val copied = FFmpegNative.bufferCopyData(handle, out)
        AvError.check(copied, "av_buffer_copy_data")
        return if (copied == out.size) out else out.copyOf(copied)
    }

    public fun writeBytes(data: ByteArray): Int {
        check(handle != 0L) { "AvBufferRef is closed" }
        return AvError.check(FFmpegNative.bufferWriteData(handle, data), "av_buffer_write_data")
    }

    /** Reallocates a private copy if the buffer is shared with other references. */
    public fun makeWritable() {
        check(handle != 0L) { "AvBufferRef is closed" }
        val next = FFmpegNative.bufferMakeWritable(handle)
        if (next == 0L) throw AvException("av_buffer_make_writable failed", FFmpegNative.lastError())
        handle = next
    }

    /** Creates another reference to the same underlying buffer. */
    public fun ref(): AvBufferRef {
        check(handle != 0L) { "AvBufferRef is closed" }
        val next = FFmpegNative.bufferRef(handle)
        if (next == 0L) throw AvException("av_buffer_ref failed", FFmpegNative.lastError())
        return AvBufferRef(next)
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.bufferUnref(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun alloc(size: Int, zeroed: Boolean = false): AvBufferRef {
            val handle = if (zeroed) FFmpegNative.bufferAllocZ(size) else FFmpegNative.bufferAlloc(size)
            if (handle == 0L) throw AvException("av_buffer_alloc failed", FFmpegNative.lastError())
            return AvBufferRef(handle)
        }
    }
}
