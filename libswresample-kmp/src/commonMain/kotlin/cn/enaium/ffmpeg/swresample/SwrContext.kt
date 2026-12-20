/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.swresample

import cn.enaium.ffmpeg.avutil.AvChannelLayout
import cn.enaium.ffmpeg.avutil.AvError
import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.avutil.AvFrame
import cn.enaium.ffmpeg.avutil.AvVersion
import cn.enaium.ffmpeg.native.FFmpegNative

/** libswresample version. */
public object Swr {
    public val version: Int get() = FFmpegNative.swresampleVersion()
    public val versionString: String get() = AvVersion.toString(version)
}

/**
 * `SwrContext`: converts audio sample rate, sample format and channel count.
 *
 * The output frame must be configured (rate/format/channels, and `nb_samples`
 * large enough for [outSamples]) before [convert].
 */
public class SwrContext private constructor(
    handle: Long,
    public val inputSampleRate: Int,
    public val inputFormat: Int,
    public val inputChannels: Int,
    public val outputSampleRate: Int,
    public val outputFormat: Int,
    public val outputChannels: Int,
) : AutoCloseable {
    public var handle: Long = handle
        private set

    public fun convert(output: AvFrame, input: AvFrame?) {
        AvError.check(
            FFmpegNative.swrConvertFrame(handle, output.handle, input?.handle ?: 0L),
            "swr_convert_frame",
        )
    }

    /** Calls raw `swr_convert` using frame planes and returns output samples. */
    public fun convertRaw(
        output: AvFrame,
        input: AvFrame?,
        outSamples: Int = output.nbSamples,
        inSamples: Int = input?.nbSamples ?: 0,
    ): Int = AvError.check(
        FFmpegNative.swrConvert(
            handle,
            output.handle,
            outSamples,
            input?.handle ?: 0L,
            inSamples,
        ),
        "swr_convert",
    )

    /** Upper bound on the output samples for [inputSamples] input samples. */
    public fun outSamples(inputSamples: Int): Int =
        AvError.check(
            FFmpegNative.swrOutSamples(handle, inputSamples),
            "swr_get_out_samples",
        )

    public val isInitialized: Boolean get() = FFmpegNative.swrIsInitialized(handle)

    /** Calls `swr_close`; the context can be reinitialized by [init]. */
    public fun closeContext() = FFmpegNative.swrClose(handle)

    public fun init() {
        AvError.check(FFmpegNative.swrInit(handle), "swr_init")
    }

    public fun delay(base: Long): Long = FFmpegNative.swrGetDelay(handle, base)

    public fun setCompensation(sampleDelta: Int, compensationDistance: Int) {
        AvError.check(
            FFmpegNative.swrSetCompensation(handle, sampleDelta, compensationDistance),
            "swr_set_compensation",
        )
    }

    /**
     * Sets the input-to-output channel mapping. Must be called on an
     * uninitialized context; create with [create]'s `initialize = false`
     * (or call [closeContext]) before calling [init].
     */
    public fun setChannelMapping(map: IntArray) {
        require(map.size == inputChannels) {
            "channel map must contain $inputChannels entries, got ${map.size}"
        }
        require(map.all { it == -1 || it in 0 until inputChannels }) {
            "channel map entries must be -1 or an input channel index in 0 until $inputChannels"
        }
        val bytes = ByteArray(map.size * 4)
        map.forEachIndexed { index, value ->
            bytes[index * 4] = value.toByte()
            bytes[index * 4 + 1] = (value shr 8).toByte()
            bytes[index * 4 + 2] = (value shr 16).toByte()
            bytes[index * 4 + 3] = (value shr 24).toByte()
        }
        AvError.check(
            FFmpegNative.swrSetChannelMapping(handle, bytes, map.size),
            "swr_set_channel_mapping",
        )
    }

    public fun dropOutput(count: Int) {
        AvError.check(FFmpegNative.swrDropOutput(handle, count), "swr_drop_output")
    }

    public fun injectSilence(count: Int) {
        AvError.check(FFmpegNative.swrInjectSilence(handle, count), "swr_inject_silence")
    }

    public fun nextPts(pts: Long): Long = FFmpegNative.swrNextPts(handle, pts)

    public fun configFrame(output: AvFrame, input: AvFrame?) {
        AvError.check(
            FFmpegNative.swrConfigFrame(handle, output.handle, input?.handle ?: 0L),
            "swr_config_frame",
        )
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.swrFree(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(
            inputSampleRate: Int,
            inputFormat: Int,
            inputChannels: Int,
            outputSampleRate: Int,
            outputFormat: Int,
            outputChannels: Int,
            initialize: Boolean = true,
        ): SwrContext {
            val handle = FFmpegNative.swrAllocSetOpts(
                outputSampleRate,
                outputFormat,
                outputChannels,
                inputSampleRate,
                inputFormat,
                inputChannels,
            )
            if (handle == 0L) {
                throw AvException(
                    "swr_alloc_set_opts2 failed",
                    FFmpegNative.lastError(),
                )
            }
            if (initialize) {
                try {
                    AvError.check(FFmpegNative.swrInit(handle), "swr_init")
                } catch (error: Throwable) {
                    FFmpegNative.swrFree(handle)
                    throw error
                }
            }
            return SwrContext(
                handle,
                inputSampleRate,
                inputFormat,
                inputChannels,
                outputSampleRate,
                outputFormat,
                outputChannels,
            )
        }

        /** Creates a resampler using explicit channel layouts. */
        public fun create(
            inputLayout: AvChannelLayout,
            inputFormat: Int,
            inputSampleRate: Int,
            outputLayout: AvChannelLayout,
            outputFormat: Int,
            outputSampleRate: Int,
            initialize: Boolean = true,
        ): SwrContext {
            val handle = FFmpegNative.swrAllocSetOpts2(
                outputLayout.handle,
                outputFormat,
                outputSampleRate,
                inputLayout.handle,
                inputFormat,
                inputSampleRate,
            )
            if (handle == 0L) {
                throw AvException("swr_alloc_set_opts2 failed", FFmpegNative.lastError())
            }
            if (initialize) {
                try {
                    AvError.check(FFmpegNative.swrInit(handle), "swr_init")
                } catch (error: Throwable) {
                    FFmpegNative.swrFree(handle)
                    throw error
                }
            }
            return SwrContext(
                handle,
                inputSampleRate,
                inputFormat,
                inputLayout.channels,
                outputSampleRate,
                outputFormat,
                outputLayout.channels,
            )
        }
    }
}
