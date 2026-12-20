/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.native

/**
 * Low-level custom AVIO callbacks used by [FFmpegNative].
 *
 * Application code should use `cn.enaium.ffmpeg.avformat.AvioContext` instead
 * of these interfaces. A negative return value is passed to FFmpeg as an
 * `AVERROR` code.
 */
public fun interface AvioReadHandler {
    /** Fills `buffer` and returns the number of bytes read, or a negative error. */
    public fun read(buffer: ByteArray): Int
}

public fun interface AvioWriteHandler {
    /**
     * Receives bytes to write. Must return `buffer.size`, or a negative error;
     * partial returns are treated as I/O errors.
     */
    public fun write(buffer: ByteArray): Int
}

public fun interface AvioSeekHandler {
    /** Returns the new position or `AVSEEK_SIZE`, or a negative error. */
    public fun seek(offset: Long, whence: Int): Long
}
