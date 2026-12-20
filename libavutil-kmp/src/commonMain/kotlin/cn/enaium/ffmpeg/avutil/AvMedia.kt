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

/** `av_image_*` and pixel-format helpers. */
public object AvImage {
    public fun bufferSize(format: Int, width: Int, height: Int, align: Int = 1): Int =
        AvError.check(
            FFmpegNative.imageBufferSize(format, width, height, align),
            "av_image_get_buffer_size",
        )

    public fun isValidSize(width: Int, height: Int): Boolean =
        FFmpegNative.imageCheckSize(width, height) == 0

    public fun linesize(format: Int, width: Int, plane: Int = 0): Int =
        AvError.check(FFmpegNative.imageLinesize(format, width, plane), "av_image_fill_linesizes")

    public fun bitsPerPixel(format: Int): Int =
        AvError.check(FFmpegNative.imageBitsPerPixel(format), "av_get_bits_per_pixel")
}

/** `av_samples_*` and sample-format helpers. */
public object AvSamples {
    public fun bufferSize(
        channels: Int,
        samples: Int,
        format: Int,
        align: Int = 0,
    ): Int = AvError.check(
        FFmpegNative.samplesBufferSize(channels, samples, format, align),
        "av_samples_get_buffer_size",
    )

    public fun isPlanar(format: Int): Boolean = FFmpegNative.sampleFmtIsPlanar(format)
    public fun packedFormat(format: Int): Int = FFmpegNative.getPackedSampleFmt(format)
    public fun planarFormat(format: Int): Int = FFmpegNative.getPlanarSampleFmt(format)
}
