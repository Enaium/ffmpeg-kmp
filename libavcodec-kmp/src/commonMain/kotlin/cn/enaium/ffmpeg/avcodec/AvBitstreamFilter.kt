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

/** An `AVBitStreamFilter` descriptor owned by FFmpeg. */
public class AvBitstreamFilter internal constructor(public val handle: Long) {
    public val name: String? get() = FFmpegNative.bsfGetName(handle)

    public companion object {
        public fun find(name: String): AvBitstreamFilter? =
            FFmpegNative.bsfFindByName(name).takeIf { it != 0L }?.let(::AvBitstreamFilter)
    }
}

/** An `AVBSFContext` (bitstream filter instance). */
public class AvBSFContext private constructor(handle: Long) : AutoCloseable {
    public var handle: Long = handle
        private set

    public fun setCodecParameters(parameters: AvCodecParameters) {
        AvError.check(
            FFmpegNative.bsfSetCodecParameters(handle, parameters.handle),
            "av_bsf_set_codec_parameters",
        )
    }

    public fun codecParameters(output: Boolean = false): AvCodecParameters =
        AvCodecParameters.borrowed(FFmpegNative.bsfGetCodecParameters(handle, output))

    public fun init() {
        AvError.check(FFmpegNative.bsfInit(handle), "av_bsf_init")
    }

    public fun sendPacket(packet: AvPacket?) {
        AvError.check(FFmpegNative.bsfSendPacket(handle, packet?.handle ?: 0L), "av_bsf_send_packet")
    }

    public fun receivePacket(): AvPacket? {
        val packet = AvPacket.create()
        val result = FFmpegNative.bsfReceivePacket(handle, packet.handle)
        if (result == AvError.EAGAIN || result == AvError.EOF) {
            packet.close()
            return null
        }
        if (result < 0) {
            packet.close()
            throw AvException("av_bsf_receive_packet failed", result)
        }
        return packet
    }

    public fun flush() = FFmpegNative.bsfFlush(handle)

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.bsfFree(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(filter: AvBitstreamFilter): AvBSFContext {
            val handle = FFmpegNative.bsfAlloc(filter.handle)
            if (handle == 0L) throw AvException("av_bsf_alloc failed", FFmpegNative.lastError())
            return AvBSFContext(handle)
        }

        public fun create(name: String): AvBSFContext {
            val filter = AvBitstreamFilter.find(name)
                ?: throw AvException("bitstream filter '$name' not found")
            return create(filter)
        }
    }
}
