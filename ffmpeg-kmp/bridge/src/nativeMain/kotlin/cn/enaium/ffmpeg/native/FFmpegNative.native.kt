@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.native

import ffmpeg_kmp.*
import kotlinx.cinterop.COpaque
import kotlinx.cinterop.CPointed
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.interpretCPointer
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeNullPtr
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value

private fun Long.asPointer(): CPointer<out CPointed>? =
    if (this == 0L) null else interpretCPointer<COpaque>(nativeNullPtr.plus(this))

private fun CPointer<out CPointed>?.asHandle(): Long = this?.rawValue?.toLong() ?: 0L

private fun packRational(num: Int, den: Int): Long =
    (num.toLong() shl 32) or (den.toLong() and 0xFFFFFFFFL)

private inline fun <R> ByteArray.withPinnedBytes(block: (CPointer<UByteVar>?, Int) -> R): R =
    if (isEmpty()) {
        block(null, 0)
    } else {
        usePinned { pinned ->
            block(pinned.addressOf(0).reinterpret(), size)
        }
    }

private class NativeAvioState(
    val read: AvioReadHandler?,
    val write: AvioWriteHandler?,
    val seek: AvioSeekHandler?,
)

private fun nativeAvioState(opaque: CPointer<out CPointed>?): NativeAvioState? =
    opaque?.asStableRef<NativeAvioState>()?.get()

private fun nativeAvioRead(opaque: CPointer<out CPointed>?, buf: CPointer<UByteVar>?, size: Int): Int {
    return try {
        if (size < 0 || (size > 0 && buf == null)) return fk_error_eio()
        if (size == 0) return 0
        val handler = nativeAvioState(opaque)?.read ?: return fk_error_eio()
        val data = ByteArray(size)
        val result = handler.read(data)
        if (result <= 0) return result
        val count = minOf(result, size)
        for (i in 0 until count) buf!![i] = data[i].toUByte()
        count
    } catch (_: Throwable) {
        fk_error_eio()
    }
}

private fun nativeAvioWrite(opaque: CPointer<out CPointed>?, buf: CPointer<UByteVar>?, size: Int): Int {
    return try {
        if (size < 0 || (size > 0 && buf == null)) return fk_error_eio()
        if (size == 0) return 0
        val handler = nativeAvioState(opaque)?.write ?: return fk_error_eio()
        val data = ByteArray(size) { buf!![it].toByte() }
        handler.write(data)
    } catch (_: Throwable) {
        fk_error_eio()
    }
}

private fun nativeAvioSeek(opaque: CPointer<out CPointed>?, offset: Long, whence: Int): Long {
    return try {
        val handler = nativeAvioState(opaque)?.seek ?: return fk_error_eio().toLong()
        handler.seek(offset, whence)
    } catch (_: Throwable) {
        fk_error_eio().toLong()
    }
}

/** cinterop implementation of [FFmpegNative]. */
public actual object FFmpegNative {
    public actual fun versionInfo(): String = fk_version_info()?.toKString().orEmpty()
    public actual fun configuration(): String = fk_configuration()?.toKString().orEmpty()
    public actual fun license(): String = fk_license()?.toKString().orEmpty()
    public actual fun lastError(): Int = fk_last_error()

    public actual fun avutilVersion(): Int = fk_avutil_version().toInt()
    public actual fun avcodecVersion(): Int = fk_avcodec_version().toInt()
    public actual fun avformatVersion(): Int = fk_avformat_version().toInt()
    public actual fun avfilterVersion(): Int = fk_avfilter_version().toInt()
    public actual fun swscaleVersion(): Int = fk_swscale_version().toInt()
    public actual fun swresampleVersion(): Int = fk_swresample_version().toInt()
    public actual fun avdeviceVersion(): Int = fk_avdevice_version().toInt()

    public actual fun logLevel(): Int = fk_log_level()
    public actual fun setLogLevel(level: Int): Unit = fk_log_set_level(level)
    public actual fun logMessage(level: Int, message: String): Unit =
        fk_log_message(level, message)

    public actual fun errorEagain(): Int = fk_error_eagain()
    public actual fun errorEof(): Int = fk_error_eof()
    public actual fun errorEio(): Int = fk_error_eio()
    public actual fun errorString(error: Int): String =
        fk_error_string(error)?.toKString().orEmpty()

    public actual fun pixFmtName(format: Int): String? = fk_pix_fmt_name(format)?.toKString()
    public actual fun pixFmtGet(name: String): Int = fk_pix_fmt_get(name)
    public actual fun sampleFmtName(format: Int): String? =
        fk_sample_fmt_name(format)?.toKString()

    public actual fun sampleFmtGet(name: String): Int = fk_sample_fmt_get(name)
    public actual fun sampleFmtBytes(format: Int): Int = fk_sample_fmt_bytes(format)

    public actual fun dictCreate(): Long = fk_dict_create().asHandle()
    public actual fun dictFree(dict: Long): Unit = fk_dict_free(dict.asPointer())
    public actual fun dictSet(dict: Long, key: String, value: String): Int =
        fk_dict_set(dict.asPointer(), key, value)

    public actual fun dictSetInt(dict: Long, key: String, value: Long): Int =
        fk_dict_set_int(dict.asPointer(), key, value)

    public actual fun dictGet(dict: Long, key: String): String? =
        fk_dict_get(dict.asPointer(), key)?.toKString()

    public actual fun dictGetInt(dict: Long, key: String, fallback: Long): Long =
        fk_dict_get_int(dict.asPointer(), key, fallback)

    public actual fun dictCount(dict: Long): Int = fk_dict_count(dict.asPointer())

    public actual fun frameAlloc(): Long = fk_frame_alloc().asHandle()
    public actual fun frameFree(frame: Long): Unit = fk_frame_free(frame.asPointer())
    public actual fun frameUnref(frame: Long): Unit = fk_frame_unref(frame.asPointer())
    public actual fun frameRef(dst: Long, src: Long): Int =
        fk_frame_ref(dst.asPointer(), src.asPointer())

    public actual fun frameGetBuffer(frame: Long, align: Int): Int =
        fk_frame_get_buffer(frame.asPointer(), align)

    public actual fun frameMakeWritable(frame: Long): Int =
        fk_frame_make_writable(frame.asPointer())

    public actual fun frameSetVideo(frame: Long, width: Int, height: Int, format: Int): Int =
        fk_frame_set_video(frame.asPointer(), width, height, format)

    public actual fun frameSetAudio(
        frame: Long,
        sampleRate: Int,
        format: Int,
        nbSamples: Int,
        channels: Int,
    ): Int = fk_frame_set_audio(frame.asPointer(), sampleRate, format, nbSamples, channels)

    public actual fun frameWidth(frame: Long): Int = fk_frame_get_width(frame.asPointer())
    public actual fun frameHeight(frame: Long): Int = fk_frame_get_height(frame.asPointer())
    public actual fun frameFormat(frame: Long): Int = fk_frame_get_format(frame.asPointer())
    public actual fun framePts(frame: Long): Long = fk_frame_get_pts(frame.asPointer())
    public actual fun setFramePts(frame: Long, pts: Long): Unit =
        fk_frame_set_pts(frame.asPointer(), pts)

    public actual fun framePktDts(frame: Long): Long = fk_frame_get_pkt_dts(frame.asPointer())
    public actual fun frameDuration(frame: Long): Long = fk_frame_get_duration(frame.asPointer())
    public actual fun frameNbSamples(frame: Long): Int = fk_frame_get_nb_samples(frame.asPointer())
    public actual fun frameSampleRate(frame: Long): Int = fk_frame_get_sample_rate(frame.asPointer())
    public actual fun frameChannels(frame: Long): Int = fk_frame_get_channels(frame.asPointer())

    public actual fun frameIsKey(frame: Long): Boolean =
        fk_frame_is_key(frame.asPointer()) != 0

    public actual fun frameSampleAspectRatioNum(frame: Long): Int =
        fk_frame_get_sample_aspect_ratio_num(frame.asPointer())

    public actual fun frameSampleAspectRatioDen(frame: Long): Int =
        fk_frame_get_sample_aspect_ratio_den(frame.asPointer())

    public actual fun setFrameSampleAspectRatio(frame: Long, num: Int, den: Int): Unit =
        fk_frame_set_sample_aspect_ratio(frame.asPointer(), num, den)

    public actual fun frameLinesize(frame: Long, plane: Int): Int =
        fk_frame_get_linesize(frame.asPointer(), plane)

    public actual fun framePlaneSize(frame: Long, plane: Int): Int =
        fk_frame_get_plane_size(frame.asPointer(), plane)

    public actual fun frameCopyPlane(frame: Long, plane: Int, out: ByteArray): Int =
        out.withPinnedBytes { data, size ->
            fk_frame_copy_plane(frame.asPointer(), plane, data, size)
        }

    public actual fun frameWritePlane(frame: Long, plane: Int, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size ->
            fk_frame_write_plane(frame.asPointer(), plane, bytes, size)
        }

    public actual fun bufferAlloc(size: Int): Long = fk_buffer_alloc(size).asHandle()
    public actual fun bufferAllocZ(size: Int): Long = fk_buffer_allocz(size).asHandle()
    public actual fun bufferRef(ref: Long): Long = fk_buffer_ref(ref.asPointer()).asHandle()
    public actual fun bufferUnref(ref: Long): Unit = fk_buffer_unref(ref.asPointer())
    public actual fun bufferIsWritable(ref: Long): Boolean =
        fk_buffer_is_writable(ref.asPointer()) != 0

    public actual fun bufferMakeWritable(ref: Long): Long =
        fk_buffer_make_writable(ref.asPointer()).asHandle()

    public actual fun bufferSize(ref: Long): Int = fk_buffer_get_size(ref.asPointer())
    public actual fun bufferCopyData(ref: Long, out: ByteArray): Int =
        out.withPinnedBytes { data, size -> fk_buffer_copy_data(ref.asPointer(), data, size) }

    public actual fun bufferWriteData(ref: Long, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size -> fk_buffer_write_data(ref.asPointer(), bytes, size) }

    public actual fun channelLayoutCreate(): Long = fk_channel_layout_create().asHandle()
    public actual fun channelLayoutFree(layout: Long): Unit =
        fk_channel_layout_free(layout.asPointer())

    public actual fun channelLayoutDefault(layout: Long, channels: Int): Int =
        fk_channel_layout_default(layout.asPointer(), channels)

    public actual fun channelLayoutFromString(layout: Long, value: String): Int =
        fk_channel_layout_from_string(layout.asPointer(), value)

    public actual fun channelLayoutCopy(dst: Long, src: Long): Int =
        fk_channel_layout_copy(dst.asPointer(), src.asPointer())

    public actual fun channelLayoutClone(src: Long): Long =
        fk_channel_layout_clone(src.asPointer()).asHandle()

    public actual fun channelLayoutCompare(a: Long, b: Long): Int =
        fk_channel_layout_compare(a.asPointer(), b.asPointer())

    public actual fun channelLayoutChannels(layout: Long): Int =
        fk_channel_layout_get_channels(layout.asPointer())

    public actual fun channelLayoutIsValid(layout: Long): Boolean =
        fk_channel_layout_is_valid(layout.asPointer()) != 0

    public actual fun channelLayoutDescribe(layout: Long): String? =
        fk_channel_layout_describe(layout.asPointer())?.toKString()

    public actual fun channelLayoutChannelAt(layout: Long, index: Int): Int =
        fk_channel_layout_channel_at(layout.asPointer(), index)

    public actual fun channelLayoutIndexOf(layout: Long, channel: Int): Int =
        fk_channel_layout_index_of_channel(layout.asPointer(), channel)

    public actual fun imageBufferSize(format: Int, width: Int, height: Int, align: Int): Int =
        fk_image_get_buffer_size(format, width, height, align)

    public actual fun imageCheckSize(width: Int, height: Int): Int =
        fk_image_check_size(width, height)

    public actual fun imageLinesize(format: Int, width: Int, plane: Int): Int =
        fk_image_get_linesize(format, width, plane)

    public actual fun imageBitsPerPixel(format: Int): Int =
        fk_image_get_bits_per_pixel(format)

    public actual fun samplesBufferSize(channels: Int, nbSamples: Int, format: Int, align: Int): Int =
        fk_samples_get_buffer_size(channels, nbSamples, format, align)

    public actual fun sampleFmtIsPlanar(format: Int): Boolean =
        fk_sample_fmt_is_planar(format) != 0

    public actual fun getPackedSampleFmt(format: Int): Int = fk_get_packed_sample_fmt(format)
    public actual fun getPlanarSampleFmt(format: Int): Int = fk_get_planar_sample_fmt(format)

    public actual fun optSet(obj: Long, name: String, value: String): Int =
        fk_opt_set(obj.asPointer(), name, value)

    public actual fun optGet(obj: Long, name: String): String? =
        fk_opt_get(obj.asPointer(), name)?.toKString()

    public actual fun optSetInt(obj: Long, name: String, value: Long): Int =
        fk_opt_set_int(obj.asPointer(), name, value)

    public actual fun optGetInt(obj: Long, name: String, fallback: Long): Long =
        fk_opt_get_int(obj.asPointer(), name, fallback)

    public actual fun optSetDouble(obj: Long, name: String, value: Double): Int =
        fk_opt_set_double(obj.asPointer(), name, value)

    public actual fun optGetDouble(obj: Long, name: String, fallback: Double): Double =
        fk_opt_get_double(obj.asPointer(), name, fallback)

    public actual fun optSetDefaults(obj: Long): Unit = fk_opt_set_defaults(obj.asPointer())
    public actual fun optFree(obj: Long): Unit = fk_opt_free(obj.asPointer())

    public actual fun avctxGetInt(ctx: Long, field: Int): Int =
        fk_avctx_get_int(ctx.asPointer(), field)

    public actual fun avctxSetInt(ctx: Long, field: Int, value: Int): Int =
        fk_avctx_set_int(ctx.asPointer(), field, value)

    public actual fun avctxGetInt64(ctx: Long, field: Int): Long =
        fk_avctx_get_int64(ctx.asPointer(), field)

    public actual fun avctxSetInt64(ctx: Long, field: Int, value: Long): Int =
        fk_avctx_set_int64(ctx.asPointer(), field, value)

    public actual fun avctxGetRational(ctx: Long, field: Int): Long = memScoped {
        val num = alloc<IntVar>()
        val den = alloc<IntVar>()
        if (fk_avctx_get_rational(ctx.asPointer(), field, num.ptr, den.ptr) < 0) {
            0L
        } else {
            packRational(num.value, den.value)
        }
    }

    public actual fun avctxSetRational(ctx: Long, field: Int, num: Int, den: Int): Int =
        fk_avctx_set_rational(ctx.asPointer(), field, num, den)

    public actual fun avctxSetExtradata(ctx: Long, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size ->
            fk_avctx_set_extradata(ctx.asPointer(), bytes, size)
        }

    public actual fun avctxExtradataSize(ctx: Long): Int =
        fk_avctx_get_extradata_size(ctx.asPointer())

    public actual fun avctxCopyExtradata(ctx: Long, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size ->
            fk_avctx_copy_extradata(ctx.asPointer(), bytes, size)
        }

    public actual fun avctxSetSubtitleHeader(ctx: Long, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size ->
            fk_avctx_set_subtitle_header(ctx.asPointer(), bytes, size)
        }

    public actual fun avctxSubtitleHeaderSize(ctx: Long): Int =
        fk_avctx_get_subtitle_header_size(ctx.asPointer())

    public actual fun avctxCopySubtitleHeader(ctx: Long, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size ->
            fk_avctx_copy_subtitle_header(ctx.asPointer(), bytes, size)
        }

    public actual fun findDecoderByName(name: String): Long =
        fk_find_decoder_by_name(name).asHandle()

    public actual fun findEncoderByName(name: String): Long =
        fk_find_encoder_by_name(name).asHandle()

    public actual fun findDecoder(id: Int): Long = fk_find_decoder(id).asHandle()
    public actual fun findEncoder(id: Int): Long = fk_find_encoder(id).asHandle()
    public actual fun codecName(codec: Long): String? =
        fk_codec_get_name(codec.asPointer())?.toKString()

    public actual fun codecId(codec: Long): Int = fk_codec_get_id(codec.asPointer())
    public actual fun codecType(codec: Long): Int = fk_codec_get_type(codec.asPointer())
    public actual fun codecIsDecoder(codec: Long): Boolean =
        fk_codec_is_decoder(codec.asPointer()) != 0

    public actual fun codecIsEncoder(codec: Long): Boolean =
        fk_codec_is_encoder(codec.asPointer()) != 0

    public actual fun codecIdFromName(name: String): Int = fk_codec_id_from_name(name)

    public actual fun avctxAlloc(codec: Long): Long = fk_avctx_alloc(codec.asPointer()).asHandle()
    public actual fun avctxFree(ctx: Long): Unit = fk_avctx_free(ctx.asPointer())
    public actual fun avctxOpen2(ctx: Long, codec: Long, dict: Long): Int =
        fk_avctx_open2(ctx.asPointer(), codec.asPointer(), dict.asPointer())

    public actual fun avctxSendPacket(ctx: Long, packet: Long): Int =
        fk_avctx_send_packet(ctx.asPointer(), packet.asPointer())

    public actual fun avctxReceiveFrame(ctx: Long, frame: Long): Int =
        fk_avctx_receive_frame(ctx.asPointer(), frame.asPointer())

    public actual fun avctxSendFrame(ctx: Long, frame: Long): Int =
        fk_avctx_send_frame(ctx.asPointer(), frame.asPointer())

    public actual fun avctxReceivePacket(ctx: Long, packet: Long): Int =
        fk_avctx_receive_packet(ctx.asPointer(), packet.asPointer())

    public actual fun avctxFlush(ctx: Long): Unit = fk_avctx_flush(ctx.asPointer())

    public actual fun packetAlloc(): Long = fk_packet_alloc().asHandle()
    public actual fun packetFree(packet: Long): Unit = fk_packet_free(packet.asPointer())
    public actual fun packetUnref(packet: Long): Unit = fk_packet_unref(packet.asPointer())
    public actual fun packetAllocData(packet: Long, size: Int): Int =
        fk_packet_alloc_data(packet.asPointer(), size)

    public actual fun packetSetData(packet: Long, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size ->
            fk_packet_set_data(packet.asPointer(), bytes, size)
        }

    public actual fun packetSize(packet: Long): Int = fk_packet_get_size(packet.asPointer())

    public actual fun packetCopyData(packet: Long, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size ->
            fk_packet_copy_data(packet.asPointer(), bytes, size)
        }

    public actual fun packetGetInt64(packet: Long, field: Int): Long =
        fk_packet_get_int64(packet.asPointer(), field)

    public actual fun packetSetInt64(packet: Long, field: Int, value: Long): Unit =
        fk_packet_set_int64(packet.asPointer(), field, value)

    public actual fun packetRescaleTs(
        packet: Long,
        srcNum: Int,
        srcDen: Int,
        dstNum: Int,
        dstDen: Int,
    ): Unit = fk_packet_rescale_ts(packet.asPointer(), srcNum, srcDen, dstNum, dstDen)

    public actual fun packetRef(dst: Long, src: Long): Int =
        fk_packet_ref(dst.asPointer(), src.asPointer())

    public actual fun packetCopyProps(dst: Long, src: Long): Int =
        fk_packet_copy_props(dst.asPointer(), src.asPointer())

    public actual fun packetMoveRef(dst: Long, src: Long): Unit =
        fk_packet_move_ref(dst.asPointer(), src.asPointer())

    public actual fun packetClone(src: Long): Long = fk_packet_clone(src.asPointer()).asHandle()
    public actual fun packetMakeRefcounted(packet: Long): Int =
        fk_packet_make_refcounted(packet.asPointer())

    public actual fun packetMakeWritable(packet: Long): Int =
        fk_packet_make_writable(packet.asPointer())

    public actual fun packetSetSideData(packet: Long, type: Int, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size ->
            fk_packet_set_side_data(packet.asPointer(), type, bytes, size)
        }

    public actual fun packetGetSideDataSize(packet: Long, type: Int): Int =
        fk_packet_get_side_data_size(packet.asPointer(), type)

    public actual fun packetCopySideData(packet: Long, type: Int, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size ->
            fk_packet_copy_side_data(packet.asPointer(), type, bytes, size)
        }

    public actual fun packetRemoveSideData(packet: Long, type: Int): Int =
        fk_packet_remove_side_data(packet.asPointer(), type)

    public actual fun packetSideDataName(type: Int): String? =
        fk_packet_side_data_name(type)?.toKString()

    public actual fun packetGetPos(packet: Long): Long = fk_packet_get_pos(packet.asPointer())
    public actual fun packetSetPos(packet: Long, pos: Long): Unit =
        fk_packet_set_pos(packet.asPointer(), pos)

    public actual fun bsfFindByName(name: String): Long = fk_bsf_find_by_name(name).asHandle()
    public actual fun bsfGetName(filter: Long): String? =
        fk_bsf_get_name(filter.asPointer())?.toKString()

    public actual fun bsfAlloc(filter: Long): Long = fk_bsf_alloc(filter.asPointer()).asHandle()
    public actual fun bsfFree(ctx: Long): Unit = fk_bsf_free(ctx.asPointer())
    public actual fun bsfInit(ctx: Long): Int = fk_bsf_init(ctx.asPointer())
    public actual fun bsfSendPacket(ctx: Long, packet: Long): Int =
        fk_bsf_send_packet(ctx.asPointer(), packet.asPointer())

    public actual fun bsfReceivePacket(ctx: Long, packet: Long): Int =
        fk_bsf_receive_packet(ctx.asPointer(), packet.asPointer())

    public actual fun bsfFlush(ctx: Long): Unit = fk_bsf_flush(ctx.asPointer())
    public actual fun bsfSetCodecParameters(ctx: Long, par: Long): Int =
        fk_bsf_set_codec_parameters(ctx.asPointer(), par.asPointer())

    public actual fun bsfGetCodecParameters(ctx: Long, output: Boolean): Long =
        fk_bsf_get_codec_parameters(ctx.asPointer(), if (output) 1 else 0).asHandle()

    public actual fun parserInit(codecId: Int): Long = fk_parser_init(codecId).asHandle()
    public actual fun parserClose(parser: Long): Unit = fk_parser_close(parser.asPointer())

    public actual fun parserParse(
        parser: Long,
        avctx: Long,
        data: ByteArray,
        out: ByteArray,
        consumed: IntArray,
    ): Int = memScoped {
        val consumedPtr = alloc<IntVar>()
        val result = if (data.isEmpty()) {
            out.withPinnedBytes { outPtr, outSize ->
                fk_parser_parse(
                    parser.asPointer(),
                    avctx.asPointer(),
                    null,
                    0,
                    outPtr,
                    outSize,
                    consumedPtr.ptr,
                )
            }
        } else {
            data.withPinnedBytes { inPtr, inSize ->
                out.withPinnedBytes { outPtr, outSize ->
                    fk_parser_parse(
                        parser.asPointer(),
                        avctx.asPointer(),
                        inPtr,
                        inSize,
                        outPtr,
                        outSize,
                        consumedPtr.ptr,
                    )
                }
            }
        }
        if (consumed.isNotEmpty()) consumed[0] = consumedPtr.value
        result
    }

    public actual fun codecparAlloc(): Long = fk_codecpar_alloc().asHandle()
    public actual fun codecparFree(par: Long): Unit = fk_codecpar_free(par.asPointer())
    public actual fun codecparFromContext(par: Long, ctx: Long): Int =
        fk_codecpar_from_context(par.asPointer(), ctx.asPointer())

    public actual fun codecparToContext(ctx: Long, par: Long): Int =
        fk_codecpar_to_context(ctx.asPointer(), par.asPointer())

    public actual fun codecparCopy(dst: Long, src: Long): Int =
        fk_codecpar_copy(dst.asPointer(), src.asPointer())

    public actual fun codecparGetInt(par: Long, field: Int): Int =
        fk_codecpar_get_int(par.asPointer(), field)

    public actual fun codecparSetInt(par: Long, field: Int, value: Int): Int =
        fk_codecpar_set_int(par.asPointer(), field, value)

    public actual fun codecparGetInt64(par: Long, field: Int): Long =
        fk_codecpar_get_int64(par.asPointer(), field)

    public actual fun codecparSetInt64(par: Long, field: Int, value: Long): Int =
        fk_codecpar_set_int64(par.asPointer(), field, value)

    public actual fun codecparGetRational(par: Long, field: Int): Long = memScoped {
        val num = alloc<IntVar>()
        val den = alloc<IntVar>()
        if (fk_codecpar_get_rational(par.asPointer(), field, num.ptr, den.ptr) < 0) {
            0L
        } else {
            packRational(num.value, den.value)
        }
    }

    public actual fun codecparSetRational(par: Long, field: Int, num: Int, den: Int): Int =
        fk_codecpar_set_rational(par.asPointer(), field, num, den)

    public actual fun codecparSetExtradata(par: Long, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size ->
            fk_codecpar_set_extradata(par.asPointer(), bytes, size)
        }

    public actual fun codecparExtradataSize(par: Long): Int =
        fk_codecpar_get_extradata_size(par.asPointer())

    public actual fun codecparCopyExtradata(par: Long, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size ->
            fk_codecpar_copy_extradata(par.asPointer(), bytes, size)
        }

    public actual fun formatFindInputFormat(name: String): Long =
        fk_format_find_input_format(name).asHandle()

    public actual fun formatFindOutputFormat(name: String): Long =
        fk_format_find_output_format(name).asHandle()

    public actual fun inputFormatName(format: Long): String? =
        fk_input_format_get_name(format.asPointer())?.toKString()

    public actual fun outputFormatName(format: Long): String? =
        fk_output_format_get_name(format.asPointer())?.toKString()

    public actual fun inputOpen(url: String, dict: Long): Long =
        fk_input_open(url, dict.asPointer()).asHandle()

    public actual fun inputOpenFormat(url: String, formatName: String, dict: Long): Long =
        fk_input_open_format(url, formatName, dict.asPointer()).asHandle()

    public actual fun inputOpenAvio(avio: Long, formatName: String?, dict: Long): Long =
        fk_input_open_avio(avio.asPointer(), formatName, dict.asPointer()).asHandle()

    public actual fun inputFindStreamInfo(ctx: Long, dict: Long): Int =
        fk_input_find_stream_info(ctx.asPointer(), dict.asPointer())

    public actual fun inputClose(ctx: Long): Unit = fk_input_close(ctx.asPointer())
    public actual fun inputReadFrame(ctx: Long, packet: Long): Int =
        fk_input_read_frame(ctx.asPointer(), packet.asPointer())

    public actual fun inputSeek(ctx: Long, streamIndex: Int, timestamp: Long, flags: Int): Int =
        fk_input_seek(ctx.asPointer(), streamIndex, timestamp, flags)

    public actual fun formatNbStreams(ctx: Long): Int = fk_format_get_nb_streams(ctx.asPointer())
    public actual fun formatGetStream(ctx: Long, index: Int): Long =
        fk_format_get_stream(ctx.asPointer(), index).asHandle()

    public actual fun formatStartTime(ctx: Long): Long = fk_format_get_start_time(ctx.asPointer())
    public actual fun formatDuration(ctx: Long): Long = fk_format_get_duration(ctx.asPointer())
    public actual fun formatName(ctx: Long): String? =
        fk_format_get_format_name(ctx.asPointer())?.toKString()

    public actual fun outputOpen(formatName: String, filename: String): Long =
        fk_output_open(formatName, filename).asHandle()

    public actual fun outputOpenAvio(formatName: String, avio: Long): Long =
        fk_output_open_avio(formatName, avio.asPointer()).asHandle()

    public actual fun outputWriteHeader(ctx: Long, dict: Long): Int =
        fk_output_write_header(ctx.asPointer(), dict.asPointer())

    public actual fun outputWritePacket(ctx: Long, packet: Long): Int =
        fk_output_write_packet(ctx.asPointer(), packet.asPointer())

    public actual fun outputWriteTrailer(ctx: Long): Int =
        fk_output_write_trailer(ctx.asPointer())

    public actual fun outputClose(ctx: Long): Unit = fk_output_close(ctx.asPointer())

    public actual fun formatNewStream(ctx: Long, codec: Long): Long =
        fk_format_new_stream(ctx.asPointer(), codec.asPointer()).asHandle()

    public actual fun streamIndex(stream: Long): Int = fk_stream_get_index(stream.asPointer())
    public actual fun streamTimeBase(stream: Long): Long = memScoped {
        val num = alloc<IntVar>()
        val den = alloc<IntVar>()
        if (fk_stream_get_time_base(stream.asPointer(), num.ptr, den.ptr) < 0) {
            0L
        } else {
            packRational(num.value, den.value)
        }
    }

    public actual fun streamSetTimeBase(stream: Long, num: Int, den: Int): Int =
        fk_stream_set_time_base(stream.asPointer(), num, den)

    public actual fun streamDuration(stream: Long): Long =
        fk_stream_get_duration(stream.asPointer())

    public actual fun streamAvgFrameRate(stream: Long): Long = memScoped {
        val num = alloc<IntVar>()
        val den = alloc<IntVar>()
        if (fk_stream_get_avg_frame_rate(stream.asPointer(), num.ptr, den.ptr) < 0) {
            0L
        } else {
            packRational(num.value, den.value)
        }
    }

    public actual fun streamCodecpar(stream: Long): Long =
        fk_stream_get_codecpar(stream.asPointer()).asHandle()

    public actual fun streamSetCodecpar(stream: Long, par: Long): Int =
        fk_stream_set_codecpar(stream.asPointer(), par.asPointer())

    public actual fun avioAlloc(
        bufferSize: Int,
        writeFlag: Boolean,
        read: AvioReadHandler?,
        write: AvioWriteHandler?,
        seek: AvioSeekHandler?,
    ): Long {
        val state = StableRef.create(NativeAvioState(read, write, seek))
        val handle = fk_avio_alloc(
            bufferSize,
            if (writeFlag) 1 else 0,
            state.asCPointer(),
            if (read != null) staticCFunction(::nativeAvioRead) else null,
            if (write != null) staticCFunction(::nativeAvioWrite) else null,
            if (seek != null) staticCFunction(::nativeAvioSeek) else null,
        ).asHandle()
        if (handle == 0L) state.dispose()
        return handle
    }

    public actual fun avioFree(avio: Long): Unit {
        if (avio == 0L) return
        val pointer = avio.asPointer()
        val opaque = fk_avio_get_opaque(pointer)
        val result = fk_avio_free(pointer)
        if (result < 0) {
            throw IllegalStateException(
                "avio_free failed: ${fk_error_string(result)?.toKString().orEmpty()}",
            )
        }
        opaque?.asStableRef<NativeAvioState>()?.dispose()
    }

    public actual fun avioFlush(avio: Long): Unit = fk_avio_flush(avio.asPointer())

    public actual fun avioOpen(url: String, flags: Int, dict: Long): Long =
        fk_avio_open(url, flags, dict.asPointer()).asHandle()

    public actual fun avioClose(avio: Long): Unit = fk_avio_close(avio.asPointer())
    public actual fun avioRead(avio: Long, out: ByteArray): Int =
        out.withPinnedBytes { data, size -> fk_avio_read(avio.asPointer(), data, size) }

    public actual fun avioWrite(avio: Long, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size -> fk_avio_write(avio.asPointer(), bytes, size) }

    public actual fun avioSeek(avio: Long, offset: Long, whence: Int): Long =
        fk_avio_seek(avio.asPointer(), offset, whence)

    public actual fun avioTell(avio: Long): Long = fk_avio_tell(avio.asPointer())
    public actual fun avioSize(avio: Long): Long = fk_avio_size(avio.asPointer())
    public actual fun avioFeof(avio: Long): Boolean = fk_avio_feof(avio.asPointer()) != 0
    public actual fun avioError(avio: Long): Int = fk_avio_error(avio.asPointer())
    public actual fun avioOpenDynBuf(): Long = fk_avio_open_dyn_buf().asHandle()
    public actual fun avioCloseDynBuf(avio: Long): Long =
        fk_avio_close_dyn_buf(avio.asPointer()).asHandle()

    public actual fun avioDynBufSize(buf: Long): Int = fk_avio_dyn_buf_size(buf.asPointer())
    public actual fun avioDynBufCopy(buf: Long, out: ByteArray): Int =
        out.withPinnedBytes { data, size -> fk_avio_dyn_buf_copy(buf.asPointer(), data, size) }

    public actual fun avioDynBufFree(buf: Long): Unit = fk_avio_dyn_buf_free(buf.asPointer())

    public actual fun formatNetworkInit(): Int = fk_format_network_init()
    public actual fun formatNetworkDeinit(): Unit = fk_format_network_deinit()
    public actual fun formatSeekFile(
        ctx: Long,
        streamIndex: Int,
        minTs: Long,
        ts: Long,
        maxTs: Long,
        flags: Int,
    ): Int = fk_format_seek_file(ctx.asPointer(), streamIndex, minTs, ts, maxTs, flags)

    public actual fun outputWriteFrame(ctx: Long, packet: Long): Int =
        fk_output_write_frame(ctx.asPointer(), packet.asPointer())

    public actual fun formatFindBestStream(ctx: Long, type: Int, wanted: Int, related: Int): Int =
        fk_format_find_best_stream(ctx.asPointer(), type, wanted, related)

    public actual fun formatFlush(ctx: Long): Int = fk_format_flush(ctx.asPointer())
    public actual fun formatMetadataCount(ctx: Long): Int =
        fk_format_metadata_count(ctx.asPointer())

    public actual fun formatMetadataKeyAt(ctx: Long, index: Int): String? =
        fk_format_metadata_key_at(ctx.asPointer(), index)?.toKString()

    public actual fun formatMetadataValueAt(ctx: Long, index: Int): String? =
        fk_format_metadata_value_at(ctx.asPointer(), index)?.toKString()

    public actual fun formatMetadataGet(ctx: Long, key: String): String? =
        fk_format_metadata_get(ctx.asPointer(), key)?.toKString()

    public actual fun formatMetadataSet(ctx: Long, key: String, value: String?): Int =
        fk_format_metadata_set(ctx.asPointer(), key, value)

    public actual fun streamMetadataCount(stream: Long): Int =
        fk_stream_metadata_count(stream.asPointer())

    public actual fun streamMetadataKeyAt(stream: Long, index: Int): String? =
        fk_stream_metadata_key_at(stream.asPointer(), index)?.toKString()

    public actual fun streamMetadataValueAt(stream: Long, index: Int): String? =
        fk_stream_metadata_value_at(stream.asPointer(), index)?.toKString()

    public actual fun streamMetadataGet(stream: Long, key: String): String? =
        fk_stream_metadata_get(stream.asPointer(), key)?.toKString()

    public actual fun streamMetadataSet(stream: Long, key: String, value: String?): Int =
        fk_stream_metadata_set(stream.asPointer(), key, value)

    public actual fun filterFindByName(name: String): Long =
        fk_filter_find_by_name(name).asHandle()

    public actual fun filterName(filter: Long): String? =
        fk_filter_get_name(filter.asPointer())?.toKString()

    public actual fun filterDescription(filter: Long): String? =
        fk_filter_get_description(filter.asPointer())?.toKString()

    public actual fun filterCount(): Int = fk_filter_count()
    public actual fun filterNameAt(index: Int): String? =
        fk_filter_name_at(index)?.toKString()

    public actual fun filterDescriptionAt(index: Int): String? =
        fk_filter_description_at(index)?.toKString()

    public actual fun graphParse(graph: Long, filters: String): Int =
        fk_graph_parse(graph.asPointer(), filters)

    public actual fun graphGetFilter(graph: Long, name: String): Long =
        fk_graph_get_filter(graph.asPointer(), name).asHandle()

    public actual fun graphDump(graph: Long): String? =
        fk_graph_dump(graph.asPointer())?.toKString()

    public actual fun graphSegmentParse(graph: Long, filters: String): Long =
        fk_graph_segment_parse(graph.asPointer(), filters).asHandle()

    public actual fun graphSegmentCreateFilters(segment: Long): Int =
        fk_graph_segment_create_filters(segment.asPointer())

    public actual fun graphSegmentApplyOpts(segment: Long): Int =
        fk_graph_segment_apply_opts(segment.asPointer())

    public actual fun graphSegmentInit(segment: Long): Int =
        fk_graph_segment_init(segment.asPointer())

    public actual fun graphSegmentLink(segment: Long): Int =
        fk_graph_segment_link(segment.asPointer())

    public actual fun graphSegmentApply(segment: Long): Int =
        fk_graph_segment_apply(segment.asPointer())

    public actual fun graphSegmentFree(segment: Long): Unit =
        fk_graph_segment_free(segment.asPointer())

    public actual fun buffersrcAddFrameFlags(src: Long, frame: Long, flags: Int): Int =
        fk_buffersrc_add_frame_flags(src.asPointer(), frame.asPointer(), flags)

    public actual fun buffersinkGetFrameFlags(sink: Long, frame: Long, flags: Int): Int =
        fk_buffersink_get_frame_flags(sink.asPointer(), frame.asPointer(), flags)

    public actual fun buffersinkGetSamples(sink: Long, frame: Long, nbSamples: Int): Int =
        fk_buffersink_get_samples(sink.asPointer(), frame.asPointer(), nbSamples)

    public actual fun buffersinkMediaType(sink: Long): Int =
        fk_buffersink_get_media_type(sink.asPointer())

    public actual fun buffersinkFormat(sink: Long): Int =
        fk_buffersink_get_format(sink.asPointer())

    public actual fun buffersinkTimeBase(sink: Long): Long = memScoped {
        val num = alloc<IntVar>()
        val den = alloc<IntVar>()
        if (fk_buffersink_get_time_base(sink.asPointer(), num.ptr, den.ptr) < 0) 0L
        else packRational(num.value, den.value)
    }

    public actual fun buffersinkFrameRate(sink: Long): Long = memScoped {
        val num = alloc<IntVar>()
        val den = alloc<IntVar>()
        if (fk_buffersink_get_frame_rate(sink.asPointer(), num.ptr, den.ptr) < 0) 0L
        else packRational(num.value, den.value)
    }

    public actual fun buffersinkWidth(sink: Long): Int =
        fk_buffersink_get_width(sink.asPointer())

    public actual fun buffersinkHeight(sink: Long): Int =
        fk_buffersink_get_height(sink.asPointer())

    public actual fun buffersinkSampleRate(sink: Long): Int =
        fk_buffersink_get_sample_rate(sink.asPointer())

    public actual fun buffersinkChannels(sink: Long): Int =
        fk_buffersink_get_channels(sink.asPointer())

    public actual fun buffersinkSampleAspectRatio(sink: Long): Long = memScoped {
        val num = alloc<IntVar>()
        val den = alloc<IntVar>()
        if (fk_buffersink_get_sample_aspect_ratio(sink.asPointer(), num.ptr, den.ptr) < 0) 0L
        else packRational(num.value, den.value)
    }

    public actual fun buffersinkGetChLayout(sink: Long): Long =
        fk_buffersink_get_ch_layout(sink.asPointer()).asHandle()

    public actual fun graphAlloc(): Long = fk_graph_alloc().asHandle()
    public actual fun graphFree(graph: Long): Unit = fk_graph_free(graph.asPointer())

    public actual fun graphCreateFilter(
        graph: Long,
        name: String,
        instanceName: String,
        args: String?,
    ): Long = fk_graph_create_filter(graph.asPointer(), name, instanceName, args).asHandle()

    public actual fun graphLink(src: Long, srcPad: Int, dst: Long, dstPad: Int): Int =
        fk_graph_link(src.asPointer(), srcPad, dst.asPointer(), dstPad)

    public actual fun graphConfig(graph: Long): Int = fk_graph_config(graph.asPointer())
    public actual fun buffersrcAddFrame(src: Long, frame: Long): Int =
        fk_buffersrc_add_frame(src.asPointer(), frame.asPointer())

    public actual fun buffersinkGetFrame(sink: Long, frame: Long): Int =
        fk_buffersink_get_frame(sink.asPointer(), frame.asPointer())

    public actual fun swsGetContext(
        srcWidth: Int,
        srcHeight: Int,
        srcFormat: Int,
        dstWidth: Int,
        dstHeight: Int,
        dstFormat: Int,
        flags: Int,
    ): Long = fk_sws_get_context(
        srcWidth,
        srcHeight,
        srcFormat,
        dstWidth,
        dstHeight,
        dstFormat,
        flags,
    ).asHandle()

    public actual fun swsFreeContext(ctx: Long): Unit = fk_sws_free_context(ctx.asPointer())
    public actual fun swsScaleFrame(ctx: Long, dst: Long, src: Long): Int =
        fk_sws_scale_frame(ctx.asPointer(), dst.asPointer(), src.asPointer())

    public actual fun swsScaleRaw(ctx: Long, dst: Long, src: Long): Int =
        fk_sws_scale(ctx.asPointer(), dst.asPointer(), src.asPointer())

    public actual fun swsFrameStart(ctx: Long, dst: Long, src: Long): Int =
        fk_sws_frame_start(ctx.asPointer(), dst.asPointer(), src.asPointer())

    public actual fun swsFrameSetup(ctx: Long, dst: Long, src: Long): Int =
        fk_sws_frame_setup(ctx.asPointer(), dst.asPointer(), src.asPointer())

    public actual fun swsFrameEnd(ctx: Long): Unit = fk_sws_frame_end(ctx.asPointer())
    public actual fun swsSendSlice(ctx: Long, start: Int, height: Int): Int =
        fk_sws_send_slice(ctx.asPointer(), start, height)

    public actual fun swsReceiveSlice(ctx: Long, start: Int, height: Int): Int =
        fk_sws_receive_slice(ctx.asPointer(), start, height)

    public actual fun swsReceiveSliceAlignment(ctx: Long): Int =
        fk_sws_receive_slice_alignment(ctx.asPointer())

    public actual fun swsIsSupportedInput(format: Int): Int = fk_sws_is_supported_input(format)
    public actual fun swsIsSupportedOutput(format: Int): Int = fk_sws_is_supported_output(format)
    public actual fun swsIsSupportedEndianness(format: Int): Int =
        fk_sws_is_supported_endianness(format)

    public actual fun swsTestFormat(format: Int, output: Int): Int =
        fk_sws_test_format(format, output)

    public actual fun swsTestColorspace(colorspace: Int, output: Int): Int =
        fk_sws_test_colorspace(colorspace, output)

    public actual fun swsTestPrimaries(primaries: Int, output: Int): Int =
        fk_sws_test_primaries(primaries, output)

    public actual fun swsTestTransfer(transfer: Int, output: Int): Int =
        fk_sws_test_transfer(transfer, output)

    public actual fun swsTestFrame(frame: Long, output: Int): Int =
        fk_sws_test_frame(frame.asPointer(), output)

    public actual fun swsGetColorspace(ctx: Long, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size -> fk_sws_get_colorspace(ctx.asPointer(), bytes, size) }

    public actual fun swsSetColorspace(
        ctx: Long,
        srcRange: Int,
        dstRange: Int,
        brightness: Int,
        contrast: Int,
        saturation: Int,
    ): Int = fk_sws_set_colorspace(
        ctx.asPointer(),
        srcRange,
        dstRange,
        brightness,
        contrast,
        saturation,
    )


    public actual fun swrAllocSetOpts(
        outSampleRate: Int,
        outFormat: Int,
        outChannels: Int,
        inSampleRate: Int,
        inFormat: Int,
        inChannels: Int,
    ): Long = fk_swr_alloc_set_opts(
        outSampleRate,
        outFormat,
        outChannels,
        inSampleRate,
        inFormat,
        inChannels,
    ).asHandle()

    public actual fun swrAllocSetOpts2(
        outLayout: Long,
        outFormat: Int,
        outSampleRate: Int,
        inLayout: Long,
        inFormat: Int,
        inSampleRate: Int,
    ): Long = fk_swr_alloc_set_opts2(
        outLayout.asPointer(),
        outFormat,
        outSampleRate,
        inLayout.asPointer(),
        inFormat,
        inSampleRate,
    ).asHandle()

    public actual fun swrIsInitialized(ctx: Long): Boolean =
        fk_swr_is_initialized(ctx.asPointer()) != 0

    public actual fun swrClose(ctx: Long): Unit = fk_swr_close(ctx.asPointer())
    public actual fun swrConvert(ctx: Long, outFrame: Long, outCount: Int, inFrame: Long, inCount: Int): Int =
        fk_swr_convert(ctx.asPointer(), outFrame.asPointer(), outCount, inFrame.asPointer(), inCount)

    public actual fun swrGetDelay(ctx: Long, base: Long): Long =
        fk_swr_get_delay(ctx.asPointer(), base)

    public actual fun swrSetCompensation(ctx: Long, sampleDelta: Int, compensationDistance: Int): Int =
        fk_swr_set_compensation(ctx.asPointer(), sampleDelta, compensationDistance)

    public actual fun swrSetChannelMapping(ctx: Long, map: ByteArray, count: Int): Int =
        map.withPinnedBytes { bytes, size ->
            fk_swr_set_channel_mapping(ctx.asPointer(), bytes, size, count)
        }

    public actual fun swrDropOutput(ctx: Long, count: Int): Int =
        fk_swr_drop_output(ctx.asPointer(), count)

    public actual fun swrInjectSilence(ctx: Long, count: Int): Int =
        fk_swr_inject_silence(ctx.asPointer(), count)

    public actual fun swrNextPts(ctx: Long, pts: Long): Long = fk_swr_next_pts(ctx.asPointer(), pts)
    public actual fun swrConfigFrame(ctx: Long, outFrame: Long, inFrame: Long): Int =
        fk_swr_config_frame(ctx.asPointer(), outFrame.asPointer(), inFrame.asPointer())


    public actual fun swrInit(ctx: Long): Int = fk_swr_init(ctx.asPointer())
    public actual fun swrConvertFrame(ctx: Long, out: Long, input: Long): Int =
        fk_swr_convert_frame(ctx.asPointer(), out.asPointer(), input.asPointer())

    public actual fun swrOutSamples(ctx: Long, inSamples: Int): Int =
        fk_swr_get_out_samples(ctx.asPointer(), inSamples)

    public actual fun swrFree(ctx: Long): Unit = fk_swr_free(ctx.asPointer())

    public actual fun deviceRegisterAll(): Unit = fk_device_register_all()
    public actual fun deviceListInputSources(device: Long, deviceName: String?, dict: Long): Long =
        fk_device_list_input_sources(device.asPointer(), deviceName, dict.asPointer()).asHandle()

    public actual fun deviceListOutputSinks(device: Long, deviceName: String?, dict: Long): Long =
        fk_device_list_output_sinks(device.asPointer(), deviceName, dict.asPointer()).asHandle()

    public actual fun deviceListDevices(formatCtx: Long): Long =
        fk_device_list_devices(formatCtx.asPointer()).asHandle()

    public actual fun deviceListFree(list: Long): Unit = fk_device_list_free(list.asPointer())
    public actual fun deviceListCount(list: Long): Int = fk_device_list_count(list.asPointer())
    public actual fun deviceListDefault(list: Long): Int = fk_device_list_default(list.asPointer())
    public actual fun deviceListName(list: Long, index: Int): String? =
        fk_device_list_name(list.asPointer(), index)?.toKString()

    public actual fun deviceListDescription(list: Long, index: Int): String? =
        fk_device_list_description(list.asPointer(), index)?.toKString()

    public actual fun deviceListMediaTypeCount(list: Long, index: Int): Int =
        fk_device_list_media_type_count(list.asPointer(), index)

    public actual fun deviceListMediaTypeAt(list: Long, index: Int, mediaIndex: Int): Int =
        fk_device_list_media_type_at(list.asPointer(), index, mediaIndex)

    public actual fun deviceAppToDevControlMessage(ctx: Long, type: Int, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size ->
            fk_device_app_to_dev_control_message(ctx.asPointer(), type, bytes, size)
        }

    public actual fun deviceDevToAppControlMessage(ctx: Long, type: Int, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size ->
            fk_device_dev_to_app_control_message(ctx.asPointer(), type, bytes, size)
        }

    public actual fun deviceConfiguration(): String? = fk_avdevice_configuration()?.toKString()
    public actual fun deviceLicense(): String? = fk_avdevice_license()?.toKString()

    // ==================== P2: libavutil hash, encoding, file ====================

    public actual fun md5Alloc(): Long = fk_md5_alloc().asHandle()
    public actual fun md5Free(ctx: Long): Unit = fk_md5_free(ctx.asPointer())
    public actual fun md5Init(ctx: Long): Unit = fk_md5_init(ctx.asPointer())
    public actual fun md5Update(ctx: Long, data: ByteArray): Unit =
        data.withPinnedBytes { bytes, size -> fk_md5_update(ctx.asPointer(), bytes, size) }

    public actual fun md5Final(ctx: Long, out: ByteArray): Unit =
        out.withPinnedBytes { bytes, size -> fk_md5_final(ctx.asPointer(), bytes, size) }

    public actual fun shaAlloc(): Long = fk_sha_alloc().asHandle()
    public actual fun shaFree(ctx: Long): Unit = fk_sha_free(ctx.asPointer())
    public actual fun shaInit(ctx: Long, bits: Int): Int =
        fk_sha_init(ctx.asPointer(), bits)

    public actual fun shaUpdate(ctx: Long, data: ByteArray): Unit =
        data.withPinnedBytes { bytes, size -> fk_sha_update(ctx.asPointer(), bytes, size) }

    public actual fun shaFinal(ctx: Long, out: ByteArray): Unit =
        out.withPinnedBytes { bytes, size -> fk_sha_final(ctx.asPointer(), bytes, size) }

    public actual fun sha512Alloc(): Long = fk_sha512_alloc().asHandle()
    public actual fun sha512Free(ctx: Long): Unit = fk_sha512_free(ctx.asPointer())
    public actual fun sha512Init(ctx: Long, bits: Int): Int =
        fk_sha512_init(ctx.asPointer(), bits)

    public actual fun sha512Update(ctx: Long, data: ByteArray): Unit =
        data.withPinnedBytes { bytes, size -> fk_sha512_update(ctx.asPointer(), bytes, size) }

    public actual fun sha512Final(ctx: Long, out: ByteArray): Unit =
        out.withPinnedBytes { bytes, size -> fk_sha512_final(ctx.asPointer(), bytes, size) }

    public actual fun hmacAlloc(type: Int): Long = fk_hmac_alloc(type).asHandle()
    public actual fun hmacFree(ctx: Long): Unit = fk_hmac_free(ctx.asPointer())
    public actual fun hmacInit(ctx: Long, key: ByteArray): Unit =
        key.withPinnedBytes { bytes, size -> fk_hmac_init(ctx.asPointer(), bytes, size) }

    public actual fun hmacUpdate(ctx: Long, data: ByteArray): Unit =
        data.withPinnedBytes { bytes, size -> fk_hmac_update(ctx.asPointer(), bytes, size) }

    public actual fun hmacFinal(ctx: Long, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size -> fk_hmac_final(ctx.asPointer(), bytes, size) }

    public actual fun crcCalc(id: Int, crc: Int, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size -> fk_crc_calc(id, crc, bytes, size) }

    public actual fun crcCalcCustom(
        le: Int,
        bits: Int,
        poly: Int,
        crc: Int,
        data: ByteArray,
    ): Int = data.withPinnedBytes { bytes, size ->
        fk_crc_calc_custom(le, bits, poly, crc, bytes, size)
    }

    public actual fun adler32Update(adler: Int, data: ByteArray): Int =
        data.withPinnedBytes { bytes, size -> fk_adler32_update(adler, bytes, size) }

    public actual fun base64Encode(data: ByteArray, out: ByteArray): Int =
        data.withPinnedBytes { dataPtr, dataSize ->
            out.withPinnedBytes { outPtr, outSize ->
                fk_base64_encode(dataPtr, dataSize, outPtr, outSize)
            }
        }

    public actual fun base64Decode(value: String, out: ByteArray): Int =
        out.withPinnedBytes { outPtr, outSize ->
            fk_base64_decode(value, outPtr, outSize)
        }

    public actual fun aesAlloc(): Long = fk_aes_alloc().asHandle()
    public actual fun aesFree(ctx: Long): Unit = fk_aes_free(ctx.asPointer())
    public actual fun aesInit(ctx: Long, key: ByteArray, keyBits: Int, decrypt: Boolean): Int =
        key.withPinnedBytes { bytes, _ ->
            fk_aes_init(ctx.asPointer(), bytes, keyBits, if (decrypt) 1 else 0)
        }

    public actual fun aesCrypt(ctx: Long, data: ByteArray, iv: ByteArray?): Int =
        data.withPinnedBytes { dataPtr, size ->
            if (iv == null) {
                fk_aes_crypt(ctx.asPointer(), dataPtr, size / 16, null)
            } else {
                iv.withPinnedBytes { ivPtr, _ ->
                    fk_aes_crypt(ctx.asPointer(), dataPtr, size / 16, ivPtr)
                }
            }
        }

    public actual fun fileMap(path: String): Long = fk_file_map(path).asHandle()
    public actual fun fileMapSize(mapping: Long): Int =
        fk_file_map_size(mapping.asPointer())

    public actual fun fileMapCopy(mapping: Long, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size -> fk_file_map_copy(mapping.asPointer(), bytes, size) }

    public actual fun fileMapClose(mapping: Long): Unit =
        fk_file_map_close(mapping.asPointer())

    // ==================== P2: libavutil hardware contexts ====================

    public actual fun hwdeviceFindType(name: String): Int = fk_hwdevice_find_type(name)
    public actual fun hwdeviceTypeName(type: Int): String? =
        fk_hwdevice_type_name(type)?.toKString()

    public actual fun hwdeviceIterateTypes(prev: Int): Int =
        fk_hwdevice_iterate_types(prev)

    public actual fun hwdeviceCtxAlloc(type: Int): Long =
        fk_hwdevice_ctx_alloc(type).asHandle()

    public actual fun hwdeviceCtxInit(ref: Long): Int = fk_hwdevice_ctx_init(ref.asPointer())
    public actual fun hwdeviceCtxCreate(
        type: Int,
        device: String?,
        dict: Long,
        flags: Int,
    ): Long = fk_hwdevice_ctx_create(type, device, dict.asPointer(), flags).asHandle()

    public actual fun hwdeviceCtxCreateDerived(type: Int, src: Long, flags: Int): Long =
        fk_hwdevice_ctx_create_derived(type, src.asPointer(), flags).asHandle()

    public actual fun hwdeviceCtxCreateDerivedOpts(
        type: Int,
        src: Long,
        dict: Long,
        flags: Int,
    ): Long = fk_hwdevice_ctx_create_derived_opts(
        type,
        src.asPointer(),
        dict.asPointer(),
        flags,
    ).asHandle()

    public actual fun hwdeviceCtxRef(ref: Long): Long =
        fk_hwdevice_ctx_ref(ref.asPointer()).asHandle()

    public actual fun hwdeviceCtxUnref(ref: Long): Unit = fk_hwdevice_ctx_unref(ref.asPointer())
    public actual fun hwdeviceCtxType(ref: Long): Int = fk_hwdevice_ctx_type(ref.asPointer())

    public actual fun hwframeCtxAlloc(deviceRef: Long): Long =
        fk_hwframe_ctx_alloc(deviceRef.asPointer()).asHandle()

    public actual fun hwframeCtxInit(ref: Long): Int = fk_hwframe_ctx_init(ref.asPointer())
    public actual fun hwframeCtxUnref(ref: Long): Unit = fk_hwframe_ctx_unref(ref.asPointer())
    public actual fun hwframeCtxGetInt(ref: Long, field: Int): Int =
        fk_hwframe_ctx_get_int(ref.asPointer(), field)

    public actual fun hwframeCtxSetInt(ref: Long, field: Int, value: Int): Int =
        fk_hwframe_ctx_set_int(ref.asPointer(), field, value)

    public actual fun hwframeGetBuffer(ctx: Long, frame: Long, flags: Int): Int =
        fk_hwframe_get_buffer(ctx.asPointer(), frame.asPointer(), flags)

    public actual fun hwframeGetTransferBuffer(ctx: Long, frame: Long): Int =
        fk_hwframe_get_transfer_buffer(ctx.asPointer(), frame.asPointer())

    public actual fun hwframeTransferData(dst: Long, src: Long, flags: Int): Int =
        fk_hwframe_transfer_data(dst.asPointer(), src.asPointer(), flags)

    public actual fun hwframeMap(dst: Long, src: Long, flags: Int): Int =
        fk_hwframe_map(dst.asPointer(), src.asPointer(), flags)

    public actual fun hwframeTransferFormatCount(ctx: Long, direction: Int): Int =
        fk_hwframe_transfer_format_count(ctx.asPointer(), direction)

    public actual fun hwframeTransferFormatAt(ctx: Long, direction: Int, index: Int): Int =
        fk_hwframe_transfer_format_at(ctx.asPointer(), direction, index)

    public actual fun hwframeCtxCreateDerived(
        format: Int,
        derivedDevice: Long,
        sourceFrames: Long,
        flags: Int,
    ): Long = fk_hwframe_ctx_create_derived(
        format,
        derivedDevice.asPointer(),
        sourceFrames.asPointer(),
        flags,
    ).asHandle()

    public actual fun hwdeviceConstraints(ref: Long): Long =
        fk_hwdevice_constraints(ref.asPointer()).asHandle()

    public actual fun hwdeviceConstraintsGetInt(constraints: Long, field: Int): Int =
        fk_hwdevice_constraints_get_int(constraints.asPointer(), field)

    public actual fun hwdeviceConstraintsFormatCount(constraints: Long, which: Int): Int =
        fk_hwdevice_constraints_format_count(constraints.asPointer(), which)

    public actual fun hwdeviceConstraintsFormatAt(
        constraints: Long,
        which: Int,
        index: Int,
    ): Int = fk_hwdevice_constraints_format_at(constraints.asPointer(), which, index)

    public actual fun hwdeviceConstraintsFree(constraints: Long): Unit =
        fk_hwdevice_constraints_free(constraints.asPointer())

    public actual fun frameSetHwFramesCtx(frame: Long, ref: Long): Int =
        fk_frame_set_hw_frames_ctx(frame.asPointer(), ref.asPointer())

    public actual fun frameGetHwFramesCtx(frame: Long): Long =
        fk_frame_get_hw_frames_ctx(frame.asPointer()).asHandle()

    public actual fun avctxSetHwDeviceCtx(ctx: Long, ref: Long): Int =
        fk_avctx_set_hw_device_ctx(ctx.asPointer(), ref.asPointer())

    public actual fun avctxGetHwDeviceCtx(ctx: Long): Long =
        fk_avctx_get_hw_device_ctx(ctx.asPointer()).asHandle()

    public actual fun avctxSetHwFramesCtx(ctx: Long, ref: Long): Int =
        fk_avctx_set_hw_frames_ctx(ctx.asPointer(), ref.asPointer())

    public actual fun avctxGetHwFramesCtx(ctx: Long): Long =
        fk_avctx_get_hw_frames_ctx(ctx.asPointer()).asHandle()

    // ==================== P2: libavcodec subtitles ====================

    public actual fun subtitleAlloc(): Long = fk_subtitle_alloc().asHandle()
    public actual fun subtitleFree(subtitle: Long): Unit =
        fk_subtitle_free(subtitle.asPointer())

    public actual fun subtitleClear(subtitle: Long): Unit =
        fk_subtitle_clear(subtitle.asPointer())

    public actual fun subtitleDecode(
        avctx: Long,
        packet: Long,
        subtitle: Long,
        got: IntArray,
    ): Int = memScoped {
        val gotVar = alloc<IntVar>()
        val result = fk_subtitle_decode(
            avctx.asPointer(),
            packet.asPointer(),
            subtitle.asPointer(),
            gotVar.ptr,
        )
        if (got.isNotEmpty()) got[0] = gotVar.value
        result
    }

    public actual fun subtitleEncode(avctx: Long, subtitle: Long, out: ByteArray): Int =
        out.withPinnedBytes { bytes, size ->
            fk_subtitle_encode(avctx.asPointer(), subtitle.asPointer(), bytes, size)
        }

    public actual fun subtitleGetInt(subtitle: Long, field: Int): Int =
        fk_subtitle_get_int(subtitle.asPointer(), field)

    public actual fun subtitleSetInt(subtitle: Long, field: Int, value: Int): Unit =
        fk_subtitle_set_int(subtitle.asPointer(), field, value)

    public actual fun subtitleGetPts(subtitle: Long): Long =
        fk_subtitle_get_pts(subtitle.asPointer())

    public actual fun subtitleSetPts(subtitle: Long, pts: Long): Unit =
        fk_subtitle_set_pts(subtitle.asPointer(), pts)

    public actual fun subtitleRectCount(subtitle: Long): Int =
        fk_subtitle_rect_count(subtitle.asPointer())

    public actual fun subtitleRectText(subtitle: Long, index: Int): String? =
        fk_subtitle_rect_text(subtitle.asPointer(), index)?.toKString()

    public actual fun subtitleRectAss(subtitle: Long, index: Int): String? =
        fk_subtitle_rect_ass(subtitle.asPointer(), index)?.toKString()

    public actual fun subtitleRectGetInt(subtitle: Long, index: Int, field: Int): Int =
        fk_subtitle_rect_get_int(subtitle.asPointer(), index, field)

    public actual fun subtitleRectLinesize(subtitle: Long, index: Int, plane: Int): Int =
        fk_subtitle_rect_get_linesize(subtitle.asPointer(), index, plane)

    public actual fun subtitleRectCopyData(
        subtitle: Long,
        index: Int,
        plane: Int,
        out: ByteArray,
    ): Int = out.withPinnedBytes { bytes, size ->
        fk_subtitle_rect_copy_data(subtitle.asPointer(), index, plane, bytes, size)
    }

    public actual fun subtitleAddRect(
        subtitle: Long,
        type: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ): Int = fk_subtitle_add_rect(subtitle.asPointer(), type, x, y, w, h)

    public actual fun subtitleRectSetText(subtitle: Long, index: Int, text: String?): Int =
        fk_subtitle_rect_set_text(subtitle.asPointer(), index, text)

    public actual fun subtitleRectSetAss(subtitle: Long, index: Int, ass: String?): Int =
        fk_subtitle_rect_set_ass(subtitle.asPointer(), index, ass)

    // ==================== P2: libavformat programs, chapters, stream groups ====================

    public actual fun formatNbPrograms(ctx: Long): Int = fk_format_nb_programs(ctx.asPointer())
    public actual fun formatGetProgram(ctx: Long, index: Int): Long =
        fk_format_get_program(ctx.asPointer(), index).asHandle()

    public actual fun formatNbChapters(ctx: Long): Int = fk_format_nb_chapters(ctx.asPointer())
    public actual fun formatGetChapter(ctx: Long, index: Int): Long =
        fk_format_get_chapter(ctx.asPointer(), index).asHandle()

    public actual fun formatNbStreamGroups(ctx: Long): Int =
        fk_format_nb_stream_groups(ctx.asPointer())

    public actual fun formatGetStreamGroup(ctx: Long, index: Int): Long =
        fk_format_get_stream_group(ctx.asPointer(), index).asHandle()

    public actual fun formatNewProgram(ctx: Long, id: Int): Long =
        fk_format_new_program(ctx.asPointer(), id).asHandle()

    public actual fun formatProgramAddStreamIndex(
        ctx: Long,
        programId: Int,
        streamIndex: Int,
    ): Int = fk_format_program_add_stream_index(ctx.asPointer(), programId, streamIndex)

    public actual fun formatFindProgramFromStream(
        ctx: Long,
        last: Long,
        streamIndex: Int,
    ): Long = fk_format_find_program_from_stream(
        ctx.asPointer(),
        last.asPointer(),
        streamIndex,
    ).asHandle()

    public actual fun formatProgramCopy(
        dst: Long,
        src: Long,
        programId: Int,
        flags: Int,
    ): Int = fk_format_program_copy(dst.asPointer(), src.asPointer(), programId, flags)

    public actual fun formatStreamGroupCreate(ctx: Long, type: Int, dict: Long): Long =
        fk_format_stream_group_create(ctx.asPointer(), type, dict.asPointer()).asHandle()

    public actual fun streamGroupAddStream(group: Long, stream: Long): Int =
        fk_stream_group_add_stream(group.asPointer(), stream.asPointer())

    public actual fun streamGroupAddStreamGroup(group: Long, child: Long): Int =
        fk_stream_group_add_stream_group(group.asPointer(), child.asPointer())

    public actual fun streamGroupName(type: Int): String? =
        fk_stream_group_name(type)?.toKString()

    public actual fun streamGroupGetInt(group: Long, field: Int): Int =
        fk_stream_group_get_int(group.asPointer(), field)

    public actual fun streamGroupSetInt(group: Long, field: Int, value: Int): Int =
        fk_stream_group_set_int(group.asPointer(), field, value)

    public actual fun streamGroupGetId(group: Long): Long =
        fk_stream_group_get_id(group.asPointer())

    public actual fun streamGroupSetId(group: Long, value: Long): Int =
        fk_stream_group_set_id(group.asPointer(), value)

    public actual fun streamGroupMetadataCount(group: Long): Int =
        fk_stream_group_metadata_count(group.asPointer())

    public actual fun streamGroupMetadataKeyAt(group: Long, index: Int): String? =
        fk_stream_group_metadata_key_at(group.asPointer(), index)?.toKString()

    public actual fun streamGroupMetadataValueAt(group: Long, index: Int): String? =
        fk_stream_group_metadata_value_at(group.asPointer(), index)?.toKString()

    public actual fun streamGroupMetadataGet(group: Long, key: String): String? =
        fk_stream_group_metadata_get(group.asPointer(), key)?.toKString()

    public actual fun streamGroupMetadataSet(group: Long, key: String, value: String?): Int =
        fk_stream_group_metadata_set(group.asPointer(), key, value)

    public actual fun streamGroupEntryType(group: Long, index: Int): Int =
        fk_stream_group_entry_type(group.asPointer(), index)

    public actual fun streamGroupEntryStream(group: Long, index: Int): Long =
        fk_stream_group_entry_stream(group.asPointer(), index).asHandle()

    public actual fun streamGroupEntryGroup(group: Long, index: Int): Long =
        fk_stream_group_entry_group(group.asPointer(), index).asHandle()

    public actual fun programGetInt(program: Long, field: Int): Int =
        fk_program_get_int(program.asPointer(), field)

    public actual fun programSetInt(program: Long, field: Int, value: Int): Int =
        fk_program_set_int(program.asPointer(), field, value)

    public actual fun programGetInt64(program: Long, field: Int): Long =
        fk_program_get_int64(program.asPointer(), field)

    public actual fun programStreamCount(program: Long): Int =
        fk_program_stream_count(program.asPointer())

    public actual fun programStreamIndexAt(program: Long, index: Int): Int =
        fk_program_stream_index_at(program.asPointer(), index)

    public actual fun programMetadataCount(program: Long): Int =
        fk_program_metadata_count(program.asPointer())

    public actual fun programMetadataKeyAt(program: Long, index: Int): String? =
        fk_program_metadata_key_at(program.asPointer(), index)?.toKString()

    public actual fun programMetadataValueAt(program: Long, index: Int): String? =
        fk_program_metadata_value_at(program.asPointer(), index)?.toKString()

    public actual fun programMetadataGet(program: Long, key: String): String? =
        fk_program_metadata_get(program.asPointer(), key)?.toKString()

    public actual fun programMetadataSet(program: Long, key: String, value: String?): Int =
        fk_program_metadata_set(program.asPointer(), key, value)

    public actual fun chapterGetId(chapter: Long): Long =
        fk_chapter_get_id(chapter.asPointer())

    public actual fun chapterTimeBase(chapter: Long): Long = memScoped {
        val num = alloc<IntVar>()
        val den = alloc<IntVar>()
        if (fk_chapter_get_time_base(chapter.asPointer(), num.ptr, den.ptr) < 0) 0L
        else packRational(num.value, den.value)
    }

    public actual fun chapterGetStart(chapter: Long): Long =
        fk_chapter_get_start(chapter.asPointer())

    public actual fun chapterGetEnd(chapter: Long): Long =
        fk_chapter_get_end(chapter.asPointer())

    public actual fun chapterMetadataCount(chapter: Long): Int =
        fk_chapter_metadata_count(chapter.asPointer())

    public actual fun chapterMetadataKeyAt(chapter: Long, index: Int): String? =
        fk_chapter_metadata_key_at(chapter.asPointer(), index)?.toKString()

    public actual fun chapterMetadataValueAt(chapter: Long, index: Int): String? =
        fk_chapter_metadata_value_at(chapter.asPointer(), index)?.toKString()

    public actual fun chapterMetadataGet(chapter: Long, key: String): String? =
        fk_chapter_metadata_get(chapter.asPointer(), key)?.toKString()

    public actual fun chapterMetadataSet(chapter: Long, key: String, value: String?): Int =
        fk_chapter_metadata_set(chapter.asPointer(), key, value)
}
