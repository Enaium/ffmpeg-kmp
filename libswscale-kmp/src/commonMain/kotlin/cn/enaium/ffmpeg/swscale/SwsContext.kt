/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.swscale

import cn.enaium.ffmpeg.avutil.AvError
import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.avutil.AvFrame
import cn.enaium.ffmpeg.avutil.AvVersion
import cn.enaium.ffmpeg.native.FFmpegNative

/** libswscale version and scaling flags. */
public object Sws {
    public val version: Int get() = FFmpegNative.swscaleVersion()
    public val versionString: String get() = AvVersion.toString(version)

    public fun isSupportedInput(format: Int): Boolean =
        FFmpegNative.swsIsSupportedInput(format) > 0

    public fun isSupportedOutput(format: Int): Boolean =
        FFmpegNative.swsIsSupportedOutput(format) > 0

    public fun isSupportedEndianness(format: Int): Boolean =
        FFmpegNative.swsIsSupportedEndianness(format) > 0

    public fun testFormat(format: Int, output: Boolean = false): Boolean =
        FFmpegNative.swsTestFormat(format, if (output) 1 else 0) > 0

    public fun testColorspace(colorspace: Int, output: Boolean = false): Boolean =
        FFmpegNative.swsTestColorspace(colorspace, if (output) 1 else 0) > 0

    public fun testPrimaries(primaries: Int, output: Boolean = false): Boolean =
        FFmpegNative.swsTestPrimaries(primaries, if (output) 1 else 0) > 0

    public fun testTransfer(transfer: Int, output: Boolean = false): Boolean =
        FFmpegNative.swsTestTransfer(transfer, if (output) 1 else 0) > 0

    public fun testFrame(frame: AvFrame, output: Boolean = false): Boolean =
        FFmpegNative.swsTestFrame(frame.handle, if (output) 1 else 0) > 0
}

/** Values returned by [SwsContext.colorspaceDetails]. */
public data class SwsColorspaceDetails(
    public val sourceRange: Int,
    public val destinationRange: Int,
    public val brightness: Int,
    public val contrast: Int,
    public val saturation: Int,
)

/** `SWS_*` flags. */
public object SwsFlag {
    public const val FAST_BILINEAR: Int = 0x1
    public const val BILINEAR: Int = 0x2
    public const val BICUBIC: Int = 0x4
    public const val X: Int = 0x8
    public const val POINT: Int = 0x10
    public const val AREA: Int = 0x20
    public const val BICUBLIN: Int = 0x40
    public const val GAUSS: Int = 0x80
    public const val SINC: Int = 0x100
    public const val LANCZOS: Int = 0x200
    public const val SPLINE: Int = 0x400
    public const val ACCURATE_ROUNDING: Int = 1 shl 18
    public const val BITEXACT: Int = 1 shl 19
    public const val UNSTABLE: Int = 1 shl 20
}

/**
 * `SwsContext`: converts frames between pixel formats and sizes.
 *
 * Destination frames must be allocated with the target width, height and
 * format before calling [scale].
 */
public class SwsContext private constructor(
    handle: Long,
    public val sourceWidth: Int,
    public val sourceHeight: Int,
    public val sourceFormat: Int,
    public val destinationWidth: Int,
    public val destinationHeight: Int,
    public val destinationFormat: Int,
) : AutoCloseable {
    public var handle: Long = handle
        private set

    public fun scale(destination: AvFrame, source: AvFrame) {
        AvError.check(
            FFmpegNative.swsScaleFrame(handle, destination.handle, source.handle),
            "sws_scale_frame",
        )
    }

    /** Calls the legacy plane-pointer `sws_scale`; returns output slice height. */
    public fun scaleRaw(destination: AvFrame, source: AvFrame): Int =
        AvError.check(
            FFmpegNative.swsScaleRaw(handle, destination.handle, source.handle),
            "sws_scale",
        )

    public fun frameStart(destination: AvFrame, source: AvFrame) {
        AvError.check(FFmpegNative.swsFrameStart(handle, destination.handle, source.handle), "sws_frame_start")
    }

    public fun frameSetup(destination: AvFrame, source: AvFrame) {
        AvError.check(FFmpegNative.swsFrameSetup(handle, destination.handle, source.handle), "sws_frame_setup")
    }

    public fun frameEnd() = FFmpegNative.swsFrameEnd(handle)

    public fun sendSlice(start: Int, height: Int) {
        AvError.check(FFmpegNative.swsSendSlice(handle, start, height), "sws_send_slice")
    }

    public fun receiveSlice(start: Int, height: Int) {
        AvError.check(FFmpegNative.swsReceiveSlice(handle, start, height), "sws_receive_slice")
    }

    public fun receiveSliceAlignment(): Int = FFmpegNative.swsReceiveSliceAlignment(handle)

    public fun colorspaceDetails(): SwsColorspaceDetails {
        val bytes = ByteArray(20)
        AvError.check(FFmpegNative.swsGetColorspace(handle, bytes), "sws_getColorspaceDetails")
        fun read(offset: Int): Int =
            (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)
        return SwsColorspaceDetails(
            sourceRange = read(0),
            destinationRange = read(4),
            brightness = read(8),
            contrast = read(12),
            saturation = read(16),
        )
    }

    public fun setColorspaceDetails(details: SwsColorspaceDetails) {
        AvError.check(
            FFmpegNative.swsSetColorspace(
                handle,
                details.sourceRange,
                details.destinationRange,
                details.brightness,
                details.contrast,
                details.saturation,
            ),
            "sws_setColorspaceDetails",
        )
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.swsFreeContext(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(
            sourceWidth: Int,
            sourceHeight: Int,
            sourceFormat: Int,
            destinationWidth: Int,
            destinationHeight: Int,
            destinationFormat: Int,
            flags: Int = SwsFlag.BILINEAR,
        ): SwsContext {
            val handle = FFmpegNative.swsGetContext(
                sourceWidth,
                sourceHeight,
                sourceFormat,
                destinationWidth,
                destinationHeight,
                destinationFormat,
                flags,
            )
            if (handle == 0L) {
                throw AvException(
                    "sws_getContext(${sourceWidth}x$sourceHeight -> " +
                        "${destinationWidth}x$destinationHeight) failed",
                    FFmpegNative.lastError(),
                )
            }
            return SwsContext(
                handle,
                sourceWidth,
                sourceHeight,
                sourceFormat,
                destinationWidth,
                destinationHeight,
                destinationFormat,
            )
        }
    }
}
