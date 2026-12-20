/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avformat

import cn.enaium.ffmpeg.avutil.AvError
import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.native.AvioReadHandler
import cn.enaium.ffmpeg.native.AvioSeekHandler
import cn.enaium.ffmpeg.native.AvioWriteHandler
import cn.enaium.ffmpeg.native.FFmpegNative

/** Reads bytes from a custom AVIO source into [buffer]. */
public fun interface AvioReadCallback {
    /**
     * Fills [buffer] and returns the number of bytes read.
     * Return [cn.enaium.ffmpeg.avutil.AvError.EOF] (or another negative
     * `AVERROR`) at end of stream/on failure.
     */
    public fun read(buffer: ByteArray): Int
}

/** Writes bytes from [buffer] to a custom AVIO sink. */
public fun interface AvioWriteCallback {
    /**
     * Must write the complete [buffer] and return `buffer.size`, or return a
     * negative `AVERROR`. Partial returns are treated as `AVERROR(EIO)`.
     */
    public fun write(buffer: ByteArray): Int
}

/** Seeks a custom AVIO source/sink. */
public fun interface AvioSeekCallback {
    /**
     * Returns the new absolute position, or the stream size when
     * `(whence and AvioSeekWhence.SIZE) != 0`, or a negative `AVERROR`.
     */
    public fun seek(offset: Long, whence: Int): Long
}

/** `whence` values passed to [AvioSeekCallback]. */
public object AvioSeekWhence {
    public const val SET: Int = 0
    public const val CUR: Int = 1
    public const val END: Int = 2
    public const val SIZE: Int = 0x10000
    public const val FORCE: Int = 0x20000
}

/** `AVIO_FLAG_*` values for [AvioContext.open]. */
public object AvioFlag {
    public const val READ: Int = 1
    public const val WRITE: Int = 2
    public const val READ_WRITE: Int = 3
    public const val DIRECT: Int = 4
    public const val NONBLOCK: Int = 8
}

/**
 * A caller-supplied `AVIOContext` backed by Kotlin callbacks.
 *
 * Pass an [AvioContext] to [AvFormatContext.openInput] or
 * [AvFormatContext.createOutput] to read or write a container without a
 * filesystem path. The format context owns no reference to this object:
 * close the format context before closing the [AvioContext].
 *
 * Do not close this context from inside one of its callbacks (`close()` then
 * throws [IllegalStateException]) or concurrently while another thread is
 * using it through FFmpeg.
 */
public class AvioContext private constructor(
    handle: Long,
    private val mode: AvioMode,
) : AutoCloseable {
    public var handle: Long = handle
        private set

    public val isOpen: Boolean get() = handle != 0L

    /** Reads up to `buffer.size` bytes; returns the count or a negative error. */
    public fun read(buffer: ByteArray): Int {
        check(handle != 0L) { "AvioContext is closed" }
        return FFmpegNative.avioRead(handle, buffer)
    }

    /** Writes [data] and throws [AvException] if FFmpeg reports an I/O error. */
    public fun write(data: ByteArray) {
        check(handle != 0L) { "AvioContext is closed" }
        AvError.check(FFmpegNative.avioWrite(handle, data), "avio_write")
    }

    /** Seeks with `whence` (`AvioSeekWhence.SET/CUR/END`). */
    public fun seek(offset: Long, whence: Int = AvioSeekWhence.SET): Long {
        check(handle != 0L) { "AvioContext is closed" }
        val result = FFmpegNative.avioSeek(handle, offset, whence)
        if (result < 0) throw AvException("avio_seek failed", result.toInt())
        return result
    }

    public fun tell(): Long {
        check(handle != 0L) { "AvioContext is closed" }
        return FFmpegNative.avioTell(handle)
    }

    public fun size(): Long {
        check(handle != 0L) { "AvioContext is closed" }
        val result = FFmpegNative.avioSize(handle)
        if (result < 0) throw AvException("avio_size failed", result.toInt())
        return result
    }

    public fun feof(): Boolean {
        check(handle != 0L) { "AvioContext is closed" }
        return FFmpegNative.avioFeof(handle)
    }

    public fun error(): Int {
        check(handle != 0L) { "AvioContext is closed" }
        return FFmpegNative.avioError(handle)
    }

    /** Flushes buffered output through the write callback. */
    public fun flush() {
        check(handle != 0L) { "AvioContext is closed" }
        FFmpegNative.avioFlush(handle)
    }

    /**
     * Closes a dynamic output created by [createDynamicBuffer] and returns
     * its bytes. Other contexts cannot use this method.
     */
    public fun finishDynamic(): ByteArray {
        check(mode == AvioMode.DYNAMIC) { "AvioContext is not a dynamic output" }
        check(handle != 0L) { "AvioContext is closed" }
        val result = FFmpegNative.avioCloseDynBuf(handle)
        handle = 0L
        if (result == 0L) throw AvException("avio_close_dyn_buf failed", FFmpegNative.lastError())
        try {
            val size = FFmpegNative.avioDynBufSize(result)
            val out = ByteArray(size)
            val copied = FFmpegNative.avioDynBufCopy(result, out)
            AvError.check(copied, "avio_get_dyn_buf")
            return if (copied == size) out else out.copyOf(copied)
        } finally {
            FFmpegNative.avioDynBufFree(result)
        }
    }

    override fun close() {
        if (handle != 0L) {
            when (mode) {
                AvioMode.CUSTOM -> FFmpegNative.avioFree(handle)
                AvioMode.OPENED -> FFmpegNative.avioClose(handle)
                AvioMode.DYNAMIC -> {
                    val result = FFmpegNative.avioCloseDynBuf(handle)
                    if (result != 0L) FFmpegNative.avioDynBufFree(result)
                }
            }
            handle = 0L
        }
    }

    public companion object {
        /**
         * Allocates a custom AVIO context.
         *
         * @param bufferSize internal FFmpeg I/O buffer size in bytes.
         * @param write `true` for an output (muxing) context, `false` for
         * input (demuxing).
         * @param read read callback; required for input.
         * @param writeCallback write callback; required for output.
         * @param seek optional seek callback. Without it FFmpeg treats the
         * stream as non-seekable.
         */
        public fun create(
            bufferSize: Int = 32 * 1024,
            write: Boolean = false,
            read: AvioReadCallback? = null,
            writeCallback: AvioWriteCallback? = null,
            seek: AvioSeekCallback? = null,
        ): AvioContext {
            if (bufferSize <= 0) throw IllegalArgumentException("bufferSize must be positive")
            if (write && writeCallback == null) {
                throw IllegalArgumentException("writeCallback is required for write=true")
            }
            if (!write && read == null) {
                throw IllegalArgumentException("read is required for write=false")
            }

            val readHandler = read?.let { callback ->
                object : AvioReadHandler {
                    override fun read(buffer: ByteArray): Int = callback.read(buffer)
                }
            }
            val writeHandler = writeCallback?.let { callback ->
                object : AvioWriteHandler {
                    override fun write(buffer: ByteArray): Int = callback.write(buffer)
                }
            }
            val seekHandler = seek?.let { callback ->
                object : AvioSeekHandler {
                    override fun seek(offset: Long, whence: Int): Long =
                        callback.seek(offset, whence)
                }
            }

            val nativeHandle = FFmpegNative.avioAlloc(
                bufferSize = bufferSize,
                writeFlag = write,
                read = readHandler,
                write = writeHandler,
                seek = seekHandler,
            )
            if (nativeHandle == 0L) {
                throw AvException("avio_alloc_context failed", FFmpegNative.lastError())
            }
            return AvioContext(nativeHandle, AvioMode.CUSTOM)
        }

        /** Opens a URL using FFmpeg's protocol layer (`avio_open2`). */
        public fun open(
            url: String,
            flags: Int = AvioFlag.READ,
            options: cn.enaium.ffmpeg.avutil.AvDictionary? = null,
        ): AvioContext {
            val nativeHandle = FFmpegNative.avioOpen(url, flags, options?.handle ?: 0L)
            if (nativeHandle == 0L) {
                throw AvException("avio_open2('$url') failed", FFmpegNative.lastError())
            }
            return AvioContext(nativeHandle, AvioMode.OPENED)
        }

        /** Opens a dynamic output buffer; call [finishDynamic] to read it. */
        public fun createDynamicBuffer(): AvioContext {
            val nativeHandle = FFmpegNative.avioOpenDynBuf()
            if (nativeHandle == 0L) {
                throw AvException("avio_open_dyn_buf failed", FFmpegNative.lastError())
            }
            return AvioContext(nativeHandle, AvioMode.DYNAMIC)
        }
    }
}

private enum class AvioMode { CUSTOM, OPENED, DYNAMIC }
