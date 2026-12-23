/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package cn.enaium.ffmpeg.native

import kotlin.io.encoding.Base64

/**
 * Web implementation of [FFmpegNative].
 *
 * The Emscripten module is instantiated synchronously on first use from the
 * embedded runtime and WebAssembly bytes, so the public API stays blocking on
 * JS and Wasm just like on the JVM and Kotlin/Native.
 *
 * Pointers are 32-bit WASM addresses; handles keep the common `Long` surface by
 * zero-extending them. 64-bit timestamps/bitrates are transported as JS numbers
 * (`fk_i64` is `double` under `__EMSCRIPTEN__`).
 */
public actual object FFmpegNative {
    init {
        WebGlue.init()
    }

    // ==================== Versions ====================

    public actual fun versionInfo(): String = WebGlue.readString(i("fk_version_info")) ?: ""
    public actual fun configuration(): String = WebGlue.readString(i("fk_configuration")) ?: ""
    public actual fun license(): String = WebGlue.readString(i("fk_license")) ?: ""
    public actual fun lastError(): Int = i("fk_last_error")

    public actual fun avutilVersion(): Int = i("fk_avutil_version")
    public actual fun avcodecVersion(): Int = i("fk_avcodec_version")
    public actual fun avformatVersion(): Int = i("fk_avformat_version")
    public actual fun avfilterVersion(): Int = i("fk_avfilter_version")
    public actual fun swscaleVersion(): Int = i("fk_swscale_version")
    public actual fun swresampleVersion(): Int = i("fk_swresample_version")
    public actual fun avdeviceVersion(): Int = i("fk_avdevice_version")

    // ==================== libavutil ====================

    public actual fun logLevel(): Int = i("fk_log_level")
    public actual fun setLogLevel(level: Int): Unit = unit("fk_log_set_level", level)
    public actual fun logMessage(level: Int, message: String): Unit =
        withString(message) { unit("fk_log_message", level, it) }

    public actual fun errorEagain(): Int = i("fk_error_eagain")
    public actual fun errorEof(): Int = i("fk_error_eof")
    public actual fun errorEio(): Int = i("fk_error_eio")
    public actual fun errorString(error: Int): String =
        WebGlue.readString(i("fk_error_string", error)) ?: ""

    public actual fun pixFmtName(format: Int): String? =
        WebGlue.readString(i("fk_pix_fmt_name", format))

    public actual fun pixFmtGet(name: String): Int = withString(name) { i("fk_pix_fmt_get", it) }
    public actual fun sampleFmtName(format: Int): String? =
        WebGlue.readString(i("fk_sample_fmt_name", format))

    public actual fun sampleFmtGet(name: String): Int = withString(name) { i("fk_sample_fmt_get", it) }
    public actual fun sampleFmtBytes(format: Int): Int = i("fk_sample_fmt_bytes", format)

    public actual fun dictCreate(): Long = i("fk_dict_create").handle()
    public actual fun dictFree(dict: Long): Unit = unit("fk_dict_free", dict.p())
    public actual fun dictSet(dict: Long, key: String, value: String): Int =
        withStrings(key, value) { k, v -> i("fk_dict_set", dict.p(), k, v) }

    public actual fun dictSetInt(dict: Long, key: String, value: Long): Int =
        withString(key) { k -> dd("fk_dict_set_int", dict.p().toDouble(), k.toDouble(), value.toDouble()).toInt() }

    public actual fun dictGet(dict: Long, key: String): String? =
        withString(key) { k -> WebGlue.readString(i("fk_dict_get", dict.p(), k)) }

    public actual fun dictGetInt(dict: Long, key: String, fallback: Long): Long =
        withString(key) { k ->
            dd("fk_dict_get_int", dict.p().toDouble(), k.toDouble(), fallback.toDouble()).toLong()
        }

    public actual fun dictCount(dict: Long): Int = i("fk_dict_count", dict.p())

    public actual fun frameAlloc(): Long = i("fk_frame_alloc").handle()
    public actual fun frameFree(frame: Long): Unit = unit("fk_frame_free", frame.p())
    public actual fun frameUnref(frame: Long): Unit = unit("fk_frame_unref", frame.p())
    public actual fun frameRef(dst: Long, src: Long): Int = i("fk_frame_ref", dst.p(), src.p())
    public actual fun frameGetBuffer(frame: Long, align: Int): Int =
        i("fk_frame_get_buffer", frame.p(), align)

    public actual fun frameMakeWritable(frame: Long): Int = i("fk_frame_make_writable", frame.p())

    public actual fun frameSetVideo(frame: Long, width: Int, height: Int, format: Int): Int =
        i("fk_frame_set_video", frame.p(), width, height, format)

    public actual fun frameSetAudio(
        frame: Long,
        sampleRate: Int,
        format: Int,
        nbSamples: Int,
        channels: Int,
    ): Int = i("fk_frame_set_audio", frame.p(), sampleRate, format, nbSamples, channels)

    public actual fun frameWidth(frame: Long): Int = i("fk_frame_get_width", frame.p())
    public actual fun frameHeight(frame: Long): Int = i("fk_frame_get_height", frame.p())
    public actual fun frameFormat(frame: Long): Int = i("fk_frame_get_format", frame.p())
    public actual fun framePts(frame: Long): Long = d("fk_frame_get_pts", frame.p()).toLong()
    public actual fun setFramePts(frame: Long, pts: Long): Unit =
        dd("fk_frame_set_pts", frame.p().toDouble(), pts.toDouble()).let { }

    public actual fun framePktDts(frame: Long): Long =
        d("fk_frame_get_pkt_dts", frame.p()).toLong()

    public actual fun frameDuration(frame: Long): Long =
        d("fk_frame_get_duration", frame.p()).toLong()

    public actual fun frameNbSamples(frame: Long): Int = i("fk_frame_get_nb_samples", frame.p())
    public actual fun frameSampleRate(frame: Long): Int = i("fk_frame_get_sample_rate", frame.p())
    public actual fun frameChannels(frame: Long): Int = i("fk_frame_get_channels", frame.p())
    public actual fun frameIsKey(frame: Long): Boolean = i("fk_frame_is_key", frame.p()) != 0

    public actual fun frameSampleAspectRatioNum(frame: Long): Int =
        i("fk_frame_get_sample_aspect_ratio_num", frame.p())

    public actual fun frameSampleAspectRatioDen(frame: Long): Int =
        i("fk_frame_get_sample_aspect_ratio_den", frame.p())

    public actual fun setFrameSampleAspectRatio(frame: Long, num: Int, den: Int): Unit =
        unit("fk_frame_set_sample_aspect_ratio", frame.p(), num, den)

    public actual fun frameLinesize(frame: Long, plane: Int): Int =
        i("fk_frame_get_linesize", frame.p(), plane)

    public actual fun framePlaneSize(frame: Long, plane: Int): Int =
        i("fk_frame_get_plane_size", frame.p(), plane)

    public actual fun frameCopyPlane(frame: Long, plane: Int, out: ByteArray): Int {
        if (out.isEmpty()) return i("fk_frame_copy_plane", frame.p(), plane, 0, 0)
        val pointer = WebGlue.alloc(out.size)
        try {
            val copied = i("fk_frame_copy_plane", frame.p(), plane, pointer, out.size)
            if (copied > 0) {
                WebGlue.readBytes(pointer, copied).copyInto(out)
            }
            return copied
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun frameWritePlane(frame: Long, plane: Int, data: ByteArray): Int {
        if (data.isEmpty()) return i("fk_frame_write_plane", frame.p(), plane, 0, 0)
        val pointer = WebGlue.writeBytes(data)
        try {
            return i("fk_frame_write_plane", frame.p(), plane, pointer, data.size)
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun bufferAlloc(size: Int): Long = i("fk_buffer_alloc", size).handle()
    public actual fun bufferAllocZ(size: Int): Long = i("fk_buffer_allocz", size).handle()
    public actual fun bufferRef(ref: Long): Long = i("fk_buffer_ref", ref.p()).handle()
    public actual fun bufferUnref(ref: Long): Unit = unit("fk_buffer_unref", ref.p())
    public actual fun bufferIsWritable(ref: Long): Boolean = i("fk_buffer_is_writable", ref.p()) != 0
    public actual fun bufferMakeWritable(ref: Long): Long =
        i("fk_buffer_make_writable", ref.p()).handle()

    public actual fun bufferSize(ref: Long): Int = i("fk_buffer_get_size", ref.p())
    public actual fun bufferCopyData(ref: Long, out: ByteArray): Int =
        copyBytes("fk_buffer_copy_data", ref.p(), out)

    public actual fun bufferWriteData(ref: Long, data: ByteArray): Int =
        writeByteCall("fk_buffer_write_data", ref.p(), data)

    public actual fun channelLayoutCreate(): Long = i("fk_channel_layout_create").handle()
    public actual fun channelLayoutFree(layout: Long): Unit =
        unit("fk_channel_layout_free", layout.p())

    public actual fun channelLayoutDefault(layout: Long, channels: Int): Int =
        i("fk_channel_layout_default", layout.p(), channels)

    public actual fun channelLayoutFromString(layout: Long, value: String): Int =
        withString(value) { v -> i("fk_channel_layout_from_string", layout.p(), v) }

    public actual fun channelLayoutCopy(dst: Long, src: Long): Int =
        i("fk_channel_layout_copy", dst.p(), src.p())

    public actual fun channelLayoutClone(src: Long): Long =
        i("fk_channel_layout_clone", src.p()).handle()

    public actual fun channelLayoutCompare(a: Long, b: Long): Int =
        i("fk_channel_layout_compare", a.p(), b.p())

    public actual fun channelLayoutChannels(layout: Long): Int =
        i("fk_channel_layout_get_channels", layout.p())

    public actual fun channelLayoutIsValid(layout: Long): Boolean =
        i("fk_channel_layout_is_valid", layout.p()) != 0

    public actual fun channelLayoutDescribe(layout: Long): String? =
        WebGlue.readString(i("fk_channel_layout_describe", layout.p()))

    public actual fun channelLayoutChannelAt(layout: Long, index: Int): Int =
        i("fk_channel_layout_channel_at", layout.p(), index)

    public actual fun channelLayoutIndexOf(layout: Long, channel: Int): Int =
        i("fk_channel_layout_index_of_channel", layout.p(), channel)

    public actual fun imageBufferSize(format: Int, width: Int, height: Int, align: Int): Int =
        i("fk_image_get_buffer_size", format, width, height, align)

    public actual fun imageCheckSize(width: Int, height: Int): Int =
        i("fk_image_check_size", width, height)

    public actual fun imageLinesize(format: Int, width: Int, plane: Int): Int =
        i("fk_image_get_linesize", format, width, plane)

    public actual fun imageBitsPerPixel(format: Int): Int =
        i("fk_image_get_bits_per_pixel", format)

    public actual fun samplesBufferSize(channels: Int, nbSamples: Int, format: Int, align: Int): Int =
        i("fk_samples_get_buffer_size", channels, nbSamples, format, align)

    public actual fun sampleFmtIsPlanar(format: Int): Boolean =
        i("fk_sample_fmt_is_planar", format) != 0

    public actual fun getPackedSampleFmt(format: Int): Int = i("fk_get_packed_sample_fmt", format)
    public actual fun getPlanarSampleFmt(format: Int): Int = i("fk_get_planar_sample_fmt", format)

    public actual fun optSet(obj: Long, name: String, value: String): Int =
        withStrings(name, value) { n, v -> i("fk_opt_set", obj.p(), n, v) }

    public actual fun optGet(obj: Long, name: String): String? =
        withString(name) { n -> WebGlue.readString(i("fk_opt_get", obj.p(), n)) }

    public actual fun optSetInt(obj: Long, name: String, value: Long): Int =
        withString(name) { n ->
            dd("fk_opt_set_int", obj.p().toDouble(), n.toDouble(), value.toDouble()).toInt()
        }

    public actual fun optGetInt(obj: Long, name: String, fallback: Long): Long =
        withString(name) { n ->
            dd("fk_opt_get_int", obj.p().toDouble(), n.toDouble(), fallback.toDouble()).toLong()
        }

    public actual fun optSetDouble(obj: Long, name: String, value: Double): Int =
        withString(name) { n ->
            dd("fk_opt_set_double", obj.p().toDouble(), n.toDouble(), value).toInt()
        }

    public actual fun optGetDouble(obj: Long, name: String, fallback: Double): Double =
        withString(name) { n ->
            dd("fk_opt_get_double", obj.p().toDouble(), n.toDouble(), fallback)
        }

    public actual fun optSetDefaults(obj: Long): Unit = unit("fk_opt_set_defaults", obj.p())
    public actual fun optFree(obj: Long): Unit = unit("fk_opt_free", obj.p())

    // ==================== libavcodec ====================

    public actual fun avctxGetInt(ctx: Long, field: Int): Int =
        i("fk_avctx_get_int", ctx.p(), field)

    public actual fun avctxSetInt(ctx: Long, field: Int, value: Int): Int =
        i("fk_avctx_set_int", ctx.p(), field, value)

    public actual fun avctxGetInt64(ctx: Long, field: Int): Long =
        d("fk_avctx_get_int64", ctx.p(), field).toLong()

    public actual fun avctxSetInt64(ctx: Long, field: Int, value: Long): Int =
        dd("fk_avctx_set_int64", ctx.p().toDouble(), field.toDouble(), value.toDouble()).toInt()

    public actual fun avctxGetRational(ctx: Long, field: Int): Long =
        readRational("fk_avctx_get_rational", ctx.p(), field)

    public actual fun avctxSetRational(ctx: Long, field: Int, num: Int, den: Int): Int =
        i("fk_avctx_set_rational", ctx.p(), field, num, den)

    public actual fun avctxSetExtradata(ctx: Long, data: ByteArray): Int =
        writeByteCall("fk_avctx_set_extradata", ctx.p(), data)

    public actual fun avctxExtradataSize(ctx: Long): Int =
        i("fk_avctx_get_extradata_size", ctx.p())

    public actual fun avctxCopyExtradata(ctx: Long, out: ByteArray): Int =
        copyBytes("fk_avctx_copy_extradata", ctx.p(), out)

    public actual fun avctxSetSubtitleHeader(ctx: Long, data: ByteArray): Int =
        writeByteCall("fk_avctx_set_subtitle_header", ctx.p(), data)

    public actual fun avctxSubtitleHeaderSize(ctx: Long): Int =
        i("fk_avctx_get_subtitle_header_size", ctx.p())

    public actual fun avctxCopySubtitleHeader(ctx: Long, out: ByteArray): Int =
        copyBytes("fk_avctx_copy_subtitle_header", ctx.p(), out)

    public actual fun findDecoderByName(name: String): Long =
        withString(name) { i("fk_find_decoder_by_name", it).handle() }

    public actual fun findEncoderByName(name: String): Long =
        withString(name) { i("fk_find_encoder_by_name", it).handle() }

    public actual fun findDecoder(id: Int): Long = i("fk_find_decoder", id).handle()
    public actual fun findEncoder(id: Int): Long = i("fk_find_encoder", id).handle()
    public actual fun codecName(codec: Long): String? =
        WebGlue.readString(i("fk_codec_get_name", codec.p()))

    public actual fun codecId(codec: Long): Int = i("fk_codec_get_id", codec.p())
    public actual fun codecType(codec: Long): Int = i("fk_codec_get_type", codec.p())
    public actual fun codecIsDecoder(codec: Long): Boolean = i("fk_codec_is_decoder", codec.p()) != 0
    public actual fun codecIsEncoder(codec: Long): Boolean = i("fk_codec_is_encoder", codec.p()) != 0
    public actual fun codecIdFromName(name: String): Int =
        withString(name) { i("fk_codec_id_from_name", it) }

    public actual fun avctxAlloc(codec: Long): Long = i("fk_avctx_alloc", codec.p()).handle()
    public actual fun avctxFree(ctx: Long): Unit = unit("fk_avctx_free", ctx.p())
    public actual fun avctxOpen2(ctx: Long, codec: Long, dict: Long): Int =
        i("fk_avctx_open2", ctx.p(), codec.p(), dict.p())

    public actual fun avctxSendPacket(ctx: Long, packet: Long): Int =
        i("fk_avctx_send_packet", ctx.p(), packet.p())

    public actual fun avctxReceiveFrame(ctx: Long, frame: Long): Int =
        i("fk_avctx_receive_frame", ctx.p(), frame.p())

    public actual fun avctxSendFrame(ctx: Long, frame: Long): Int =
        i("fk_avctx_send_frame", ctx.p(), frame.p())

    public actual fun avctxReceivePacket(ctx: Long, packet: Long): Int =
        i("fk_avctx_receive_packet", ctx.p(), packet.p())

    public actual fun avctxFlush(ctx: Long): Unit = unit("fk_avctx_flush", ctx.p())

    public actual fun packetAlloc(): Long = i("fk_packet_alloc").handle()
    public actual fun packetFree(packet: Long): Unit = unit("fk_packet_free", packet.p())
    public actual fun packetUnref(packet: Long): Unit = unit("fk_packet_unref", packet.p())
    public actual fun packetAllocData(packet: Long, size: Int): Int =
        i("fk_packet_alloc_data", packet.p(), size)

    public actual fun packetSetData(packet: Long, data: ByteArray): Int =
        writeByteCall("fk_packet_set_data", packet.p(), data)

    public actual fun packetSize(packet: Long): Int = i("fk_packet_get_size", packet.p())
    public actual fun packetCopyData(packet: Long, out: ByteArray): Int =
        copyBytes("fk_packet_copy_data", packet.p(), out)

    public actual fun packetGetInt64(packet: Long, field: Int): Long =
        d("fk_packet_get_int64", packet.p(), field).toLong()

    public actual fun packetSetInt64(packet: Long, field: Int, value: Long): Unit =
        dd("fk_packet_set_int64", packet.p().toDouble(), field.toDouble(), value.toDouble()).let { }

    public actual fun packetRescaleTs(
        packet: Long,
        srcNum: Int,
        srcDen: Int,
        dstNum: Int,
        dstDen: Int,
    ): Unit = unit("fk_packet_rescale_ts", packet.p(), srcNum, srcDen, dstNum, dstDen)

    public actual fun packetRef(dst: Long, src: Long): Int = i("fk_packet_ref", dst.p(), src.p())
    public actual fun packetCopyProps(dst: Long, src: Long): Int =
        i("fk_packet_copy_props", dst.p(), src.p())

    public actual fun packetMoveRef(dst: Long, src: Long): Unit =
        unit("fk_packet_move_ref", dst.p(), src.p())

    public actual fun packetClone(src: Long): Long = i("fk_packet_clone", src.p()).handle()
    public actual fun packetMakeRefcounted(packet: Long): Int =
        i("fk_packet_make_refcounted", packet.p())

    public actual fun packetMakeWritable(packet: Long): Int =
        i("fk_packet_make_writable", packet.p())

    public actual fun packetSetSideData(packet: Long, type: Int, data: ByteArray): Int {
        if (data.isEmpty()) return i("fk_packet_set_side_data", packet.p(), type, 0, 0)
        val pointer = WebGlue.writeBytes(data)
        try {
            return i("fk_packet_set_side_data", packet.p(), type, pointer, data.size)
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun packetGetSideDataSize(packet: Long, type: Int): Int =
        i("fk_packet_get_side_data_size", packet.p(), type)

    public actual fun packetCopySideData(packet: Long, type: Int, out: ByteArray): Int {
        if (out.isEmpty()) return i("fk_packet_copy_side_data", packet.p(), type, 0, 0)
        val pointer = WebGlue.alloc(out.size)
        try {
            val copied = i("fk_packet_copy_side_data", packet.p(), type, pointer, out.size)
            if (copied > 0) WebGlue.readBytes(pointer, copied).copyInto(out)
            return copied
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun packetRemoveSideData(packet: Long, type: Int): Int =
        i("fk_packet_remove_side_data", packet.p(), type)

    public actual fun packetSideDataName(type: Int): String? =
        WebGlue.readString(i("fk_packet_side_data_name", type))

    public actual fun packetGetPos(packet: Long): Long =
        d("fk_packet_get_pos", packet.p()).toLong()

    public actual fun packetSetPos(packet: Long, pos: Long): Unit =
        dd("fk_packet_set_pos", packet.p().toDouble(), pos.toDouble()).let { }

    public actual fun bsfFindByName(name: String): Long =
        withString(name) { i("fk_bsf_find_by_name", it).handle() }

    public actual fun bsfGetName(filter: Long): String? =
        WebGlue.readString(i("fk_bsf_get_name", filter.p()))

    public actual fun bsfAlloc(filter: Long): Long = i("fk_bsf_alloc", filter.p()).handle()
    public actual fun bsfFree(ctx: Long): Unit = unit("fk_bsf_free", ctx.p())
    public actual fun bsfInit(ctx: Long): Int = i("fk_bsf_init", ctx.p())
    public actual fun bsfSendPacket(ctx: Long, packet: Long): Int =
        i("fk_bsf_send_packet", ctx.p(), packet.p())

    public actual fun bsfReceivePacket(ctx: Long, packet: Long): Int =
        i("fk_bsf_receive_packet", ctx.p(), packet.p())

    public actual fun bsfFlush(ctx: Long): Unit = unit("fk_bsf_flush", ctx.p())
    public actual fun bsfSetCodecParameters(ctx: Long, par: Long): Int =
        i("fk_bsf_set_codec_parameters", ctx.p(), par.p())

    public actual fun bsfGetCodecParameters(ctx: Long, output: Boolean): Long =
        i("fk_bsf_get_codec_parameters", ctx.p(), if (output) 1 else 0).handle()

    public actual fun parserInit(codecId: Int): Long = i("fk_parser_init", codecId).handle()
    public actual fun parserClose(parser: Long): Unit = unit("fk_parser_close", parser.p())

    public actual fun parserParse(
        parser: Long,
        avctx: Long,
        data: ByteArray,
        out: ByteArray,
        consumed: IntArray,
    ): Int {
        val input = if (data.isEmpty()) 0 else WebGlue.writeBytes(data)
        val output = if (out.isEmpty()) 0 else WebGlue.alloc(out.size)
        val consumedPtr = WebGlue.alloc(4)
        try {
            val result = i(
                "fk_parser_parse",
                parser.p(),
                avctx.p(),
                input,
                data.size,
                output,
                out.size,
                consumedPtr,
            )
            if (consumed.isNotEmpty()) consumed[0] = WebGlue.readInt(consumedPtr)
            if (result > 0 && output != 0) {
                WebGlue.readBytes(output, result).copyInto(out)
            }
            return result
        } finally {
            if (input != 0) WebGlue.free(input)
            if (output != 0) WebGlue.free(output)
            WebGlue.free(consumedPtr)
        }
    }

    public actual fun codecparAlloc(): Long = i("fk_codecpar_alloc").handle()
    public actual fun codecparFree(par: Long): Unit = unit("fk_codecpar_free", par.p())
    public actual fun codecparFromContext(par: Long, ctx: Long): Int =
        i("fk_codecpar_from_context", par.p(), ctx.p())

    public actual fun codecparToContext(ctx: Long, par: Long): Int =
        i("fk_codecpar_to_context", ctx.p(), par.p())

    public actual fun codecparCopy(dst: Long, src: Long): Int =
        i("fk_codecpar_copy", dst.p(), src.p())

    public actual fun codecparGetInt(par: Long, field: Int): Int =
        i("fk_codecpar_get_int", par.p(), field)

    public actual fun codecparSetInt(par: Long, field: Int, value: Int): Int =
        i("fk_codecpar_set_int", par.p(), field, value)

    public actual fun codecparGetInt64(par: Long, field: Int): Long =
        d("fk_codecpar_get_int64", par.p(), field).toLong()

    public actual fun codecparSetInt64(par: Long, field: Int, value: Long): Int =
        dd("fk_codecpar_set_int64", par.p().toDouble(), field.toDouble(), value.toDouble()).toInt()

    public actual fun codecparGetRational(par: Long, field: Int): Long =
        readRational("fk_codecpar_get_rational", par.p(), field)

    public actual fun codecparSetRational(par: Long, field: Int, num: Int, den: Int): Int =
        i("fk_codecpar_set_rational", par.p(), field, num, den)

    public actual fun codecparSetExtradata(par: Long, data: ByteArray): Int =
        writeByteCall("fk_codecpar_set_extradata", par.p(), data)

    public actual fun codecparExtradataSize(par: Long): Int =
        i("fk_codecpar_get_extradata_size", par.p())

    public actual fun codecparCopyExtradata(par: Long, out: ByteArray): Int =
        copyBytes("fk_codecpar_copy_extradata", par.p(), out)

    // ==================== libavformat ====================

    public actual fun formatFindInputFormat(name: String): Long =
        withString(name) { i("fk_format_find_input_format", it).handle() }

    public actual fun formatFindOutputFormat(name: String): Long =
        withString(name) { i("fk_format_find_output_format", it).handle() }

    public actual fun inputFormatName(format: Long): String? =
        WebGlue.readString(i("fk_input_format_get_name", format.p()))

    public actual fun outputFormatName(format: Long): String? =
        WebGlue.readString(i("fk_output_format_get_name", format.p()))

    public actual fun inputOpen(url: String, dict: Long): Long =
        withString(url) { i("fk_input_open", it, dict.p()).handle() }

    public actual fun inputOpenFormat(url: String, formatName: String, dict: Long): Long =
        withStrings(url, formatName) { u, f -> i("fk_input_open_format", u, f, dict.p()).handle() }

    public actual fun inputOpenAvio(avio: Long, formatName: String?, dict: Long): Long =
        if (formatName == null) {
            i("fk_input_open_avio", avio.p(), 0, dict.p()).handle()
        } else {
            withString(formatName) { f -> i("fk_input_open_avio", avio.p(), f, dict.p()).handle() }
        }

    public actual fun inputFindStreamInfo(ctx: Long, dict: Long): Int =
        i("fk_input_find_stream_info", ctx.p(), dict.p())

    public actual fun inputClose(ctx: Long): Unit = unit("fk_input_close", ctx.p())

    public actual fun inputReadFrame(ctx: Long, packet: Long): Int =
        i("fk_input_read_frame", ctx.p(), packet.p())

    public actual fun inputSeek(ctx: Long, streamIndex: Int, timestamp: Long, flags: Int): Int =
        dd("fk_input_seek", ctx.p().toDouble(), streamIndex.toDouble(), timestamp.toDouble(), flags.toDouble()).toInt()

    public actual fun formatNbStreams(ctx: Long): Int = i("fk_format_get_nb_streams", ctx.p())
    public actual fun formatGetStream(ctx: Long, index: Int): Long =
        i("fk_format_get_stream", ctx.p(), index).handle()

    public actual fun formatStartTime(ctx: Long): Long =
        d("fk_format_get_start_time", ctx.p()).toLong()

    public actual fun formatDuration(ctx: Long): Long =
        d("fk_format_get_duration", ctx.p()).toLong()

    public actual fun formatName(ctx: Long): String? =
        WebGlue.readString(i("fk_format_get_format_name", ctx.p()))

    public actual fun outputOpen(formatName: String, filename: String): Long =
        withStrings(formatName, filename) { f, n ->
            i("fk_output_open", f, n).handle()
        }

    public actual fun outputOpenAvio(formatName: String, avio: Long): Long =
        withString(formatName) { f -> i("fk_output_open_avio", f, avio.p()).handle() }

    public actual fun outputWriteHeader(ctx: Long, dict: Long): Int =
        i("fk_output_write_header", ctx.p(), dict.p())

    public actual fun outputWritePacket(ctx: Long, packet: Long): Int =
        i("fk_output_write_packet", ctx.p(), packet.p())

    public actual fun outputWriteTrailer(ctx: Long): Int = i("fk_output_write_trailer", ctx.p())
    public actual fun outputClose(ctx: Long): Unit = unit("fk_output_close", ctx.p())

    public actual fun formatNewStream(ctx: Long, codec: Long): Long =
        i("fk_format_new_stream", ctx.p(), codec.p()).handle()

    public actual fun streamIndex(stream: Long): Int = i("fk_stream_get_index", stream.p())
    public actual fun streamTimeBase(stream: Long): Long =
        readRational("fk_stream_get_time_base", stream.p())

    public actual fun streamSetTimeBase(stream: Long, num: Int, den: Int): Int =
        i("fk_stream_set_time_base", stream.p(), num, den)

    public actual fun streamDuration(stream: Long): Long =
        d("fk_stream_get_duration", stream.p()).toLong()

    public actual fun streamAvgFrameRate(stream: Long): Long =
        readRational("fk_stream_get_avg_frame_rate", stream.p())

    public actual fun streamCodecpar(stream: Long): Long =
        i("fk_stream_get_codecpar", stream.p()).handle()

    public actual fun streamSetCodecpar(stream: Long, par: Long): Int =
        i("fk_stream_set_codecpar", stream.p(), par.p())

    public actual fun avioAlloc(
        bufferSize: Int,
        writeFlag: Boolean,
        read: AvioReadHandler?,
        write: AvioWriteHandler?,
        seek: AvioSeekHandler?,
    ): Long {
        val readFn: ((Int) -> String)? = read?.let { handler ->
            { size ->
                val data = ByteArray(size)
                val count = try {
                    handler.read(data)
                } catch (_: Throwable) {
                    errorEio()
                }
                if (count < 0) {
                    "E$count"
                } else {
                    "D" + Base64.Default.encode(data.copyOf(minOf(count, size)))
                }
            }
        }
        val writeFn: ((String) -> Int)? = write?.let { handler ->
            { encoded ->
                try {
                    handler.write(Base64.Default.decode(encoded))
                } catch (_: Throwable) {
                    errorEio()
                }
            }
        }
        val seekFn: ((Double, Int) -> Double)? = seek?.let { handler ->
            { offset, whence ->
                try {
                    handler.seek(offset.toLong(), whence).toDouble()
                } catch (_: Throwable) {
                    errorEio().toDouble()
                }
            }
        }
        return WebGlue.registerAvio(bufferSize, writeFlag, readFn, writeFn, seekFn).toLong() and 0xFFFFFFFFL
    }

    public actual fun avioFree(avio: Long): Unit {
        if (avio == 0L) return
        val result = i("fk_avio_free", avio.p())
        if (result < 0) {
            val message = WebGlue.readString(i("fk_error_string", result)).orEmpty()
            throw IllegalStateException("avio_free failed: $message")
        }
        WebGlue.unregisterAvio(avio.toInt())
    }

    public actual fun avioFlush(avio: Long): Unit = unit("fk_avio_flush", avio.p())

    public actual fun avioOpen(url: String, flags: Int, dict: Long): Long =
        withString(url) { u -> i("fk_avio_open", u, flags, dict.p()).handle() }

    public actual fun avioClose(avio: Long): Unit = unit("fk_avio_close", avio.p())
    public actual fun avioRead(avio: Long, out: ByteArray): Int =
        copyBytes("fk_avio_read", avio.p(), out)

    public actual fun avioWrite(avio: Long, data: ByteArray): Int =
        writeByteCall("fk_avio_write", avio.p(), data)

    public actual fun avioSeek(avio: Long, offset: Long, whence: Int): Long =
        dd("fk_avio_seek", avio.p().toDouble(), offset.toDouble(), whence.toDouble()).toLong()

    public actual fun avioTell(avio: Long): Long = d("fk_avio_tell", avio.p()).toLong()
    public actual fun avioSize(avio: Long): Long = d("fk_avio_size", avio.p()).toLong()
    public actual fun avioFeof(avio: Long): Boolean = i("fk_avio_feof", avio.p()) != 0
    public actual fun avioError(avio: Long): Int = i("fk_avio_error", avio.p())
    public actual fun avioOpenDynBuf(): Long = i("fk_avio_open_dyn_buf").handle()
    public actual fun avioCloseDynBuf(avio: Long): Long =
        i("fk_avio_close_dyn_buf", avio.p()).handle()

    public actual fun avioDynBufSize(buf: Long): Int = i("fk_avio_dyn_buf_size", buf.p())
    public actual fun avioDynBufCopy(buf: Long, out: ByteArray): Int =
        copyBytes("fk_avio_dyn_buf_copy", buf.p(), out)

    public actual fun avioDynBufFree(buf: Long): Unit = unit("fk_avio_dyn_buf_free", buf.p())

    public actual fun formatNetworkInit(): Int = i("fk_format_network_init")
    public actual fun formatNetworkDeinit(): Unit = unit("fk_format_network_deinit")
    public actual fun formatSeekFile(
        ctx: Long,
        streamIndex: Int,
        minTs: Long,
        ts: Long,
        maxTs: Long,
        flags: Int,
    ): Int = dd(
        "fk_format_seek_file",
        ctx.p().toDouble(),
        streamIndex.toDouble(),
        minTs.toDouble(),
        ts.toDouble(),
        maxTs.toDouble(),
        flags.toDouble(),
    ).toInt()

    public actual fun outputWriteFrame(ctx: Long, packet: Long): Int =
        i("fk_output_write_frame", ctx.p(), packet.p())

    public actual fun formatFindBestStream(ctx: Long, type: Int, wanted: Int, related: Int): Int =
        i("fk_format_find_best_stream", ctx.p(), type, wanted, related)

    public actual fun formatFlush(ctx: Long): Int = i("fk_format_flush", ctx.p())
    public actual fun formatMetadataCount(ctx: Long): Int =
        i("fk_format_metadata_count", ctx.p())

    public actual fun formatMetadataKeyAt(ctx: Long, index: Int): String? =
        WebGlue.readString(i("fk_format_metadata_key_at", ctx.p(), index))

    public actual fun formatMetadataValueAt(ctx: Long, index: Int): String? =
        WebGlue.readString(i("fk_format_metadata_value_at", ctx.p(), index))

    public actual fun formatMetadataGet(ctx: Long, key: String): String? =
        withString(key) { k -> WebGlue.readString(i("fk_format_metadata_get", ctx.p(), k)) }

    public actual fun formatMetadataSet(ctx: Long, key: String, value: String?): Int =
        withString(key) { k ->
            if (value == null) {
                i("fk_format_metadata_set", ctx.p(), k, 0)
            } else {
                withString(value) { v -> i("fk_format_metadata_set", ctx.p(), k, v) }
            }
        }

    public actual fun streamMetadataCount(stream: Long): Int =
        i("fk_stream_metadata_count", stream.p())

    public actual fun streamMetadataKeyAt(stream: Long, index: Int): String? =
        WebGlue.readString(i("fk_stream_metadata_key_at", stream.p(), index))

    public actual fun streamMetadataValueAt(stream: Long, index: Int): String? =
        WebGlue.readString(i("fk_stream_metadata_value_at", stream.p(), index))

    public actual fun streamMetadataGet(stream: Long, key: String): String? =
        withString(key) { k -> WebGlue.readString(i("fk_stream_metadata_get", stream.p(), k)) }

    public actual fun streamMetadataSet(stream: Long, key: String, value: String?): Int =
        withString(key) { k ->
            if (value == null) {
                i("fk_stream_metadata_set", stream.p(), k, 0)
            } else {
                withString(value) { v -> i("fk_stream_metadata_set", stream.p(), k, v) }
            }
        }


    // ==================== libavfilter ====================
    public actual fun filterFindByName(name: String): Long =
        withString(name) { i("fk_filter_find_by_name", it).handle() }

    public actual fun filterName(filter: Long): String? =
        WebGlue.readString(i("fk_filter_get_name", filter.p()))

    public actual fun filterDescription(filter: Long): String? =
        WebGlue.readString(i("fk_filter_get_description", filter.p()))

    public actual fun filterCount(): Int = i("fk_filter_count")
    public actual fun filterNameAt(index: Int): String? =
        WebGlue.readString(i("fk_filter_name_at", index))

    public actual fun filterDescriptionAt(index: Int): String? =
        WebGlue.readString(i("fk_filter_description_at", index))

    public actual fun graphParse(graph: Long, filters: String): Int =
        withString(filters) { i("fk_graph_parse", graph.p(), it) }

    public actual fun graphGetFilter(graph: Long, name: String): Long =
        withString(name) { i("fk_graph_get_filter", graph.p(), it).handle() }

    public actual fun graphDump(graph: Long): String? =
        WebGlue.readString(i("fk_graph_dump", graph.p()))

    public actual fun graphSegmentParse(graph: Long, filters: String): Long =
        withString(filters) { i("fk_graph_segment_parse", graph.p(), it).handle() }

    public actual fun graphSegmentCreateFilters(segment: Long): Int =
        i("fk_graph_segment_create_filters", segment.p())

    public actual fun graphSegmentApplyOpts(segment: Long): Int =
        i("fk_graph_segment_apply_opts", segment.p())

    public actual fun graphSegmentInit(segment: Long): Int =
        i("fk_graph_segment_init", segment.p())

    public actual fun graphSegmentLink(segment: Long): Int =
        i("fk_graph_segment_link", segment.p())

    public actual fun graphSegmentApply(segment: Long): Int =
        i("fk_graph_segment_apply", segment.p())

    public actual fun graphSegmentFree(segment: Long): Unit =
        unit("fk_graph_segment_free", segment.p())

    public actual fun buffersrcAddFrameFlags(src: Long, frame: Long, flags: Int): Int =
        i("fk_buffersrc_add_frame_flags", src.p(), frame.p(), flags)

    public actual fun buffersinkGetFrameFlags(sink: Long, frame: Long, flags: Int): Int =
        i("fk_buffersink_get_frame_flags", sink.p(), frame.p(), flags)

    public actual fun buffersinkGetSamples(sink: Long, frame: Long, nbSamples: Int): Int =
        i("fk_buffersink_get_samples", sink.p(), frame.p(), nbSamples)

    public actual fun buffersinkMediaType(sink: Long): Int =
        i("fk_buffersink_get_media_type", sink.p())

    public actual fun buffersinkFormat(sink: Long): Int =
        i("fk_buffersink_get_format", sink.p())

    public actual fun buffersinkTimeBase(sink: Long): Long =
        readTwoInts("fk_buffersink_get_time_base", sink.p())

    public actual fun buffersinkFrameRate(sink: Long): Long =
        readTwoInts("fk_buffersink_get_frame_rate", sink.p())

    public actual fun buffersinkWidth(sink: Long): Int =
        i("fk_buffersink_get_width", sink.p())

    public actual fun buffersinkHeight(sink: Long): Int =
        i("fk_buffersink_get_height", sink.p())

    public actual fun buffersinkSampleRate(sink: Long): Int =
        i("fk_buffersink_get_sample_rate", sink.p())

    public actual fun buffersinkChannels(sink: Long): Int =
        i("fk_buffersink_get_channels", sink.p())

    public actual fun buffersinkSampleAspectRatio(sink: Long): Long =
        readTwoInts("fk_buffersink_get_sample_aspect_ratio", sink.p())

    public actual fun buffersinkGetChLayout(sink: Long): Long =
        i("fk_buffersink_get_ch_layout", sink.p()).handle()


    public actual fun graphAlloc(): Long = i("fk_graph_alloc").handle()
    public actual fun graphFree(graph: Long): Unit = unit("fk_graph_free", graph.p())

    public actual fun graphCreateFilter(
        graph: Long,
        name: String,
        instanceName: String,
        args: String?,
    ): Long = withStrings(name, instanceName) { n, instance ->
        val a = if (args == null) 0 else WebGlue.writeString(args)
        try {
            i("fk_graph_create_filter", graph.p(), n, instance, a).handle()
        } finally {
            if (a != 0) WebGlue.free(a)
        }
    }

    public actual fun graphLink(src: Long, srcPad: Int, dst: Long, dstPad: Int): Int =
        i("fk_graph_link", src.p(), srcPad, dst.p(), dstPad)

    public actual fun graphConfig(graph: Long): Int = i("fk_graph_config", graph.p())

    public actual fun buffersrcAddFrame(src: Long, frame: Long): Int =
        i("fk_buffersrc_add_frame", src.p(), frame.p())

    public actual fun buffersinkGetFrame(sink: Long, frame: Long): Int =
        i("fk_buffersink_get_frame", sink.p(), frame.p())

    // ==================== libswscale ====================

    public actual fun swsGetContext(
        srcWidth: Int,
        srcHeight: Int,
        srcFormat: Int,
        dstWidth: Int,
        dstHeight: Int,
        dstFormat: Int,
        flags: Int,
    ): Long = i(
        "fk_sws_get_context",
        srcWidth,
        srcHeight,
        srcFormat,
        dstWidth,
        dstHeight,
        dstFormat,
        flags,
    ).handle()

    public actual fun swsFreeContext(ctx: Long): Unit = unit("fk_sws_free_context", ctx.p())
    public actual fun swsScaleFrame(ctx: Long, dst: Long, src: Long): Int =
        i("fk_sws_scale_frame", ctx.p(), dst.p(), src.p())

    public actual fun swsScaleRaw(ctx: Long, dst: Long, src: Long): Int =
        i("fk_sws_scale", ctx.p(), dst.p(), src.p())

    public actual fun swsFrameStart(ctx: Long, dst: Long, src: Long): Int =
        i("fk_sws_frame_start", ctx.p(), dst.p(), src.p())

    public actual fun swsFrameSetup(ctx: Long, dst: Long, src: Long): Int =
        i("fk_sws_frame_setup", ctx.p(), dst.p(), src.p())

    public actual fun swsFrameEnd(ctx: Long): Unit = unit("fk_sws_frame_end", ctx.p())
    public actual fun swsSendSlice(ctx: Long, start: Int, height: Int): Int =
        i("fk_sws_send_slice", ctx.p(), start, height)

    public actual fun swsReceiveSlice(ctx: Long, start: Int, height: Int): Int =
        i("fk_sws_receive_slice", ctx.p(), start, height)

    public actual fun swsReceiveSliceAlignment(ctx: Long): Int =
        i("fk_sws_receive_slice_alignment", ctx.p())

    public actual fun swsIsSupportedInput(format: Int): Int = i("fk_sws_is_supported_input", format)
    public actual fun swsIsSupportedOutput(format: Int): Int = i("fk_sws_is_supported_output", format)
    public actual fun swsIsSupportedEndianness(format: Int): Int =
        i("fk_sws_is_supported_endianness", format)

    public actual fun swsTestFormat(format: Int, output: Int): Int =
        i("fk_sws_test_format", format, output)

    public actual fun swsTestColorspace(colorspace: Int, output: Int): Int =
        i("fk_sws_test_colorspace", colorspace, output)

    public actual fun swsTestPrimaries(primaries: Int, output: Int): Int =
        i("fk_sws_test_primaries", primaries, output)

    public actual fun swsTestTransfer(transfer: Int, output: Int): Int =
        i("fk_sws_test_transfer", transfer, output)

    public actual fun swsTestFrame(frame: Long, output: Int): Int =
        i("fk_sws_test_frame", frame.p(), output)

    public actual fun swsGetColorspace(ctx: Long, out: ByteArray): Int {
        if (out.size < 20) return i("fk_sws_get_colorspace", ctx.p(), 0, 0)
        val pointer = WebGlue.alloc(20)
        try {
            val result = i("fk_sws_get_colorspace", ctx.p(), pointer, 20)
            if (result >= 0) WebGlue.readBytes(pointer, 20).copyInto(out, 0, 0, 20)
            return result
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun swsSetColorspace(
        ctx: Long,
        srcRange: Int,
        dstRange: Int,
        brightness: Int,
        contrast: Int,
        saturation: Int,
    ): Int = i(
        "fk_sws_set_colorspace",
        ctx.p(),
        srcRange,
        dstRange,
        brightness,
        contrast,
        saturation,
    )


    // ==================== libswresample ====================

    public actual fun swrAllocSetOpts(
        outSampleRate: Int,
        outFormat: Int,
        outChannels: Int,
        inSampleRate: Int,
        inFormat: Int,
        inChannels: Int,
    ): Long = i(
        "fk_swr_alloc_set_opts",
        outSampleRate,
        outFormat,
        outChannels,
        inSampleRate,
        inFormat,
        inChannels,
    ).handle()

    public actual fun swrInit(ctx: Long): Int = i("fk_swr_init", ctx.p())
    public actual fun swrConvertFrame(ctx: Long, out: Long, input: Long): Int =
        i("fk_swr_convert_frame", ctx.p(), out.p(), input.p())

    public actual fun swrOutSamples(ctx: Long, inSamples: Int): Int =
        i("fk_swr_get_out_samples", ctx.p(), inSamples)

    public actual fun swrFree(ctx: Long): Unit = unit("fk_swr_free", ctx.p())

    public actual fun swrAllocSetOpts2(
        outLayout: Long,
        outFormat: Int,
        outSampleRate: Int,
        inLayout: Long,
        inFormat: Int,
        inSampleRate: Int,
    ): Long = i(
        "fk_swr_alloc_set_opts2",
        outLayout.p(),
        outFormat,
        outSampleRate,
        inLayout.p(),
        inFormat,
        inSampleRate,
    ).handle()

    public actual fun swrIsInitialized(ctx: Long): Boolean =
        i("fk_swr_is_initialized", ctx.p()) != 0

    public actual fun swrClose(ctx: Long): Unit = unit("fk_swr_close", ctx.p())
    public actual fun swrConvert(ctx: Long, outFrame: Long, outCount: Int, inFrame: Long, inCount: Int): Int =
        i("fk_swr_convert", ctx.p(), outFrame.p(), outCount, inFrame.p(), inCount)

    public actual fun swrGetDelay(ctx: Long, base: Long): Long =
        dd("fk_swr_get_delay", ctx.p().toDouble(), base.toDouble()).toLong()

    public actual fun swrSetCompensation(ctx: Long, sampleDelta: Int, compensationDistance: Int): Int =
        i("fk_swr_set_compensation", ctx.p(), sampleDelta, compensationDistance)

    public actual fun swrSetChannelMapping(ctx: Long, map: ByteArray, count: Int): Int {
        if (map.isEmpty()) return i("fk_swr_set_channel_mapping", ctx.p(), 0, 0, count)
        val pointer = WebGlue.writeBytes(map)
        try {
            return i("fk_swr_set_channel_mapping", ctx.p(), pointer, map.size, count)
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun swrDropOutput(ctx: Long, count: Int): Int =
        i("fk_swr_drop_output", ctx.p(), count)

    public actual fun swrInjectSilence(ctx: Long, count: Int): Int =
        i("fk_swr_inject_silence", ctx.p(), count)

    public actual fun swrNextPts(ctx: Long, pts: Long): Long =
        dd("fk_swr_next_pts", ctx.p().toDouble(), pts.toDouble()).toLong()

    public actual fun swrConfigFrame(ctx: Long, outFrame: Long, inFrame: Long): Int =
        i("fk_swr_config_frame", ctx.p(), outFrame.p(), inFrame.p())


    // ==================== libavdevice ====================

    public actual fun deviceRegisterAll(): Unit = unit("fk_device_register_all")
    public actual fun deviceListInputSources(device: Long, deviceName: String?, dict: Long): Long =
        if (deviceName == null) {
            i("fk_device_list_input_sources", device.p(), 0, dict.p()).handle()
        } else {
            withString(deviceName) { n ->
                i("fk_device_list_input_sources", device.p(), n, dict.p()).handle()
            }
        }

    public actual fun deviceListOutputSinks(device: Long, deviceName: String?, dict: Long): Long =
        if (deviceName == null) {
            i("fk_device_list_output_sinks", device.p(), 0, dict.p()).handle()
        } else {
            withString(deviceName) { n ->
                i("fk_device_list_output_sinks", device.p(), n, dict.p()).handle()
            }
        }

    public actual fun deviceListDevices(formatCtx: Long): Long =
        i("fk_device_list_devices", formatCtx.p()).handle()

    public actual fun deviceListFree(list: Long): Unit = unit("fk_device_list_free", list.p())
    public actual fun deviceListCount(list: Long): Int = i("fk_device_list_count", list.p())
    public actual fun deviceListDefault(list: Long): Int = i("fk_device_list_default", list.p())
    public actual fun deviceListName(list: Long, index: Int): String? =
        WebGlue.readString(i("fk_device_list_name", list.p(), index))

    public actual fun deviceListDescription(list: Long, index: Int): String? =
        WebGlue.readString(i("fk_device_list_description", list.p(), index))

    public actual fun deviceListMediaTypeCount(list: Long, index: Int): Int =
        i("fk_device_list_media_type_count", list.p(), index)

    public actual fun deviceListMediaTypeAt(list: Long, index: Int, mediaIndex: Int): Int =
        i("fk_device_list_media_type_at", list.p(), index, mediaIndex)

    public actual fun deviceAppToDevControlMessage(ctx: Long, type: Int, data: ByteArray): Int {
        if (data.isEmpty()) return i("fk_device_app_to_dev_control_message", ctx.p(), type, 0, 0)
        val pointer = WebGlue.writeBytes(data)
        try {
            return i("fk_device_app_to_dev_control_message", ctx.p(), type, pointer, data.size)
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun deviceDevToAppControlMessage(ctx: Long, type: Int, data: ByteArray): Int {
        if (data.isEmpty()) return i("fk_device_dev_to_app_control_message", ctx.p(), type, 0, 0)
        val pointer = WebGlue.writeBytes(data)
        try {
            return i("fk_device_dev_to_app_control_message", ctx.p(), type, pointer, data.size)
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun deviceConfiguration(): String? =
        WebGlue.readString(i("fk_avdevice_configuration"))

    public actual fun deviceLicense(): String? = WebGlue.readString(i("fk_avdevice_license"))

    // ==================== helpers ====================

    private fun Long.p(): Int = toInt()
    private fun Int.handle(): Long = toLong() and 0xFFFFFFFFL

    private fun i(
        name: String,
        a: Int = 0,
        b: Int = 0,
        c: Int = 0,
        d: Int = 0,
        e: Int = 0,
        f: Int = 0,
        g: Int = 0,
    ): Int = WebGlue.callInt(name, a, b, c, d, e, f, g)

    private fun d(
        name: String,
        a: Int = 0,
        b: Int = 0,
        c: Int = 0,
        d: Int = 0,
        e: Int = 0,
        f: Int = 0,
        g: Int = 0,
    ): Double = WebGlue.callDouble(
        name,
        a.toDouble(),
        b.toDouble(),
        c.toDouble(),
        d.toDouble(),
        e.toDouble(),
        f.toDouble(),
        g.toDouble(),
    )

    private fun dd(
        name: String,
        a: Double = 0.0,
        b: Double = 0.0,
        c: Double = 0.0,
        d: Double = 0.0,
        e: Double = 0.0,
        f: Double = 0.0,
        g: Double = 0.0,
    ): Double = WebGlue.callDouble(name, a, b, c, d, e, f, g)

    private fun unit(
        name: String,
        a: Int = 0,
        b: Int = 0,
        c: Int = 0,
        d: Int = 0,
        e: Int = 0,
        f: Int = 0,
        g: Int = 0,
    ) {
        WebGlue.callInt(name, a, b, c, d, e, f, g)
    }

    private inline fun <R> withString(value: String, block: (Int) -> R): R {
        val pointer = WebGlue.writeString(value)
        try {
            return block(pointer)
        } finally {
            WebGlue.free(pointer)
        }
    }

    private inline fun <R> withStrings(a: String, b: String, block: (Int, Int) -> R): R =
        withString(a) { p1 -> withString(b) { p2 -> block(p1, p2) } }

    private fun writeByteCall(name: String, handle: Int, data: ByteArray): Int {
        if (data.isEmpty()) return i(name, handle, 0, 0)
        val pointer = WebGlue.writeBytes(data)
        try {
            return i(name, handle, pointer, data.size)
        } finally {
            WebGlue.free(pointer)
        }
    }

    private fun copyBytes(name: String, handle: Int, out: ByteArray): Int {
        if (out.isEmpty()) return i(name, handle, 0, 0)
        val pointer = WebGlue.alloc(out.size)
        try {
            val copied = i(name, handle, pointer, out.size)
            if (copied > 0) WebGlue.readBytes(pointer, copied).copyInto(out)
            return copied
        } finally {
            WebGlue.free(pointer)
        }
    }

    private fun readTwoInts(name: String, handle: Int): Long {
        val pointer = WebGlue.alloc(8)
        try {
            val result = i(name, handle, pointer, pointer + 4)
            if (result < 0) return 0L
            val num = WebGlue.readInt(pointer)
            val den = WebGlue.readInt(pointer + 4)
            return (num.toLong() shl 32) or (den.toLong() and 0xFFFFFFFFL)
        } finally {
            WebGlue.free(pointer)
        }
    }

    private fun readRational(name: String, handle: Int, field: Int = 0): Long {
        val pointer = WebGlue.alloc(8)
        try {
            val result = if (name == "fk_stream_get_time_base" || name == "fk_stream_get_avg_frame_rate") {
                i(name, handle, pointer, pointer + 4)
            } else {
                i(name, handle, field, pointer, pointer + 4)
            }
            if (result < 0) return 0L
            val num = WebGlue.readInt(pointer)
            val den = WebGlue.readInt(pointer + 4)
            return (num.toLong() shl 32) or (den.toLong() and 0xFFFFFFFFL)
        } finally {
            WebGlue.free(pointer)
        }
    }

    // ==================== P2: libavutil hash, encoding, file ====================

    public actual fun md5Alloc(): Long = i("fk_md5_alloc").handle()
    public actual fun md5Free(ctx: Long): Unit = unit("fk_md5_free", ctx.p())
    public actual fun md5Init(ctx: Long): Unit = unit("fk_md5_init", ctx.p())
    public actual fun md5Update(ctx: Long, data: ByteArray): Unit =
        writeByteCall("fk_md5_update", ctx.p(), data).let { }

    public actual fun md5Final(ctx: Long, out: ByteArray): Unit =
        copyBytes("fk_md5_final", ctx.p(), out).let { }

    public actual fun shaAlloc(): Long = i("fk_sha_alloc").handle()
    public actual fun shaFree(ctx: Long): Unit = unit("fk_sha_free", ctx.p())
    public actual fun shaInit(ctx: Long, bits: Int): Int = i("fk_sha_init", ctx.p(), bits)
    public actual fun shaUpdate(ctx: Long, data: ByteArray): Unit =
        writeByteCall("fk_sha_update", ctx.p(), data).let { }

    public actual fun shaFinal(ctx: Long, out: ByteArray): Unit =
        copyBytes("fk_sha_final", ctx.p(), out).let { }

    public actual fun sha512Alloc(): Long = i("fk_sha512_alloc").handle()
    public actual fun sha512Free(ctx: Long): Unit = unit("fk_sha512_free", ctx.p())
    public actual fun sha512Init(ctx: Long, bits: Int): Int =
        i("fk_sha512_init", ctx.p(), bits)

    public actual fun sha512Update(ctx: Long, data: ByteArray): Unit =
        writeByteCall("fk_sha512_update", ctx.p(), data).let { }

    public actual fun sha512Final(ctx: Long, out: ByteArray): Unit =
        copyBytes("fk_sha512_final", ctx.p(), out).let { }

    public actual fun hmacAlloc(type: Int): Long = i("fk_hmac_alloc", type).handle()
    public actual fun hmacFree(ctx: Long): Unit = unit("fk_hmac_free", ctx.p())
    public actual fun hmacInit(ctx: Long, key: ByteArray): Unit =
        writeByteCall("fk_hmac_init", ctx.p(), key).let { }

    public actual fun hmacUpdate(ctx: Long, data: ByteArray): Unit =
        writeByteCall("fk_hmac_update", ctx.p(), data).let { }

    public actual fun hmacFinal(ctx: Long, out: ByteArray): Int =
        copyBytes("fk_hmac_final", ctx.p(), out)

    public actual fun crcCalc(id: Int, crc: Int, data: ByteArray): Int {
        if (data.isEmpty()) return i("fk_crc_calc", id, crc, 0, 0)
        val pointer = WebGlue.writeBytes(data)
        try {
            return i("fk_crc_calc", id, crc, pointer, data.size)
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun crcCalcCustom(
        le: Int,
        bits: Int,
        poly: Int,
        crc: Int,
        data: ByteArray,
    ): Int {
        if (data.isEmpty()) return i("fk_crc_calc_custom", le, bits, poly, crc, 0, 0)
        val pointer = WebGlue.writeBytes(data)
        try {
            return i("fk_crc_calc_custom", le, bits, poly, crc, pointer, data.size)
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun adler32Update(adler: Int, data: ByteArray): Int {
        if (data.isEmpty()) return i("fk_adler32_update", adler, 0, 0)
        val pointer = WebGlue.writeBytes(data)
        try {
            return i("fk_adler32_update", adler, pointer, data.size)
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun base64Encode(data: ByteArray, out: ByteArray): Int {
        if (out.isEmpty()) return i("fk_base64_encode", 0, 0, 0, 0)
        val dataPtr = if (data.isEmpty()) 0 else WebGlue.writeBytes(data)
        val outPtr = WebGlue.alloc(out.size)
        try {
            val result = i(
                "fk_base64_encode",
                dataPtr,
                data.size,
                outPtr,
                out.size,
            )
            if (result >= 0) {
                WebGlue.readBytes(outPtr, out.size).copyInto(out)
            }
            return result
        } finally {
            if (dataPtr != 0) WebGlue.free(dataPtr)
            WebGlue.free(outPtr)
        }
    }

    public actual fun base64Decode(value: String, out: ByteArray): Int {
        if (out.isEmpty()) {
            return withString(value) { v -> i("fk_base64_decode", v, 0, 0) }
        }
        val outPtr = WebGlue.alloc(out.size)
        try {
            val result = withString(value) { v ->
                i("fk_base64_decode", v, outPtr, out.size)
            }
            if (result >= 0) {
                WebGlue.readBytes(outPtr, out.size).copyInto(out)
            }
            return result
        } finally {
            WebGlue.free(outPtr)
        }
    }

    public actual fun aesAlloc(): Long = i("fk_aes_alloc").handle()
    public actual fun aesFree(ctx: Long): Unit = unit("fk_aes_free", ctx.p())

    public actual fun aesInit(ctx: Long, key: ByteArray, keyBits: Int, decrypt: Boolean): Int {
        val keyPtr = WebGlue.writeBytes(key)
        try {
            return i("fk_aes_init", ctx.p(), keyPtr, keyBits, if (decrypt) 1 else 0)
        } finally {
            WebGlue.free(keyPtr)
        }
    }

    public actual fun aesCrypt(ctx: Long, data: ByteArray, iv: ByteArray?): Int {
        if (data.isEmpty()) return 0
        val dataPtr = WebGlue.writeBytes(data)
        val ivPtr = iv?.let { WebGlue.writeBytes(it) } ?: 0
        try {
            val result = i(
                "fk_aes_crypt",
                ctx.p(),
                dataPtr,
                data.size / 16,
                ivPtr,
            )
            if (result >= 0) {
                WebGlue.readBytes(dataPtr, data.size).copyInto(data)
                if (iv != null && ivPtr != 0) {
                    WebGlue.readBytes(ivPtr, iv.size).copyInto(iv)
                }
            }
            return result
        } finally {
            WebGlue.free(dataPtr)
            if (ivPtr != 0) WebGlue.free(ivPtr)
        }
    }

    public actual fun fileMap(path: String): Long =
        withString(path) { p -> i("fk_file_map", p).handle() }

    public actual fun fileMapSize(mapping: Long): Int =
        i("fk_file_map_size", mapping.p())

    public actual fun fileMapCopy(mapping: Long, out: ByteArray): Int {
        if (out.isEmpty()) return i("fk_file_map_copy", mapping.p(), 0, 0)
        val pointer = WebGlue.alloc(out.size)
        try {
            val result = i("fk_file_map_copy", mapping.p(), pointer, out.size)
            if (result > 0) WebGlue.readBytes(pointer, result).copyInto(out)
            return result
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun fileMapClose(mapping: Long): Unit =
        unit("fk_file_map_close", mapping.p())

    // ==================== P2: libavutil hardware contexts ====================

    public actual fun hwdeviceFindType(name: String): Int =
        withString(name) { it -> i("fk_hwdevice_find_type", it) }

    public actual fun hwdeviceTypeName(type: Int): String? =
        WebGlue.readString(i("fk_hwdevice_type_name", type))

    public actual fun hwdeviceIterateTypes(prev: Int): Int =
        i("fk_hwdevice_iterate_types", prev)

    public actual fun hwdeviceCtxAlloc(type: Int): Long =
        i("fk_hwdevice_ctx_alloc", type).handle()

    public actual fun hwdeviceCtxInit(ref: Long): Int = i("fk_hwdevice_ctx_init", ref.p())

    public actual fun hwdeviceCtxCreate(
        type: Int,
        device: String?,
        dict: Long,
        flags: Int,
    ): Long = if (device == null) {
        i("fk_hwdevice_ctx_create", type, 0, dict.p(), flags).handle()
    } else {
        withString(device) { d ->
            i("fk_hwdevice_ctx_create", type, d, dict.p(), flags).handle()
        }
    }

    public actual fun hwdeviceCtxCreateDerived(type: Int, src: Long, flags: Int): Long =
        i("fk_hwdevice_ctx_create_derived", type, src.p(), flags).handle()

    public actual fun hwdeviceCtxCreateDerivedOpts(
        type: Int,
        src: Long,
        dict: Long,
        flags: Int,
    ): Long = i(
        "fk_hwdevice_ctx_create_derived_opts",
        type,
        src.p(),
        dict.p(),
        flags,
    ).handle()

    public actual fun hwdeviceCtxRef(ref: Long): Long =
        i("fk_hwdevice_ctx_ref", ref.p()).handle()

    public actual fun hwdeviceCtxUnref(ref: Long): Unit =
        unit("fk_hwdevice_ctx_unref", ref.p())

    public actual fun hwdeviceCtxType(ref: Long): Int =
        i("fk_hwdevice_ctx_type", ref.p())

    public actual fun hwframeCtxAlloc(deviceRef: Long): Long =
        i("fk_hwframe_ctx_alloc", deviceRef.p()).handle()

    public actual fun hwframeCtxInit(ref: Long): Int = i("fk_hwframe_ctx_init", ref.p())
    public actual fun hwframeCtxUnref(ref: Long): Unit = unit("fk_hwframe_ctx_unref", ref.p())
    public actual fun hwframeCtxGetInt(ref: Long, field: Int): Int =
        i("fk_hwframe_ctx_get_int", ref.p(), field)

    public actual fun hwframeCtxSetInt(ref: Long, field: Int, value: Int): Int =
        i("fk_hwframe_ctx_set_int", ref.p(), field, value)

    public actual fun hwframeGetBuffer(ctx: Long, frame: Long, flags: Int): Int =
        i("fk_hwframe_get_buffer", ctx.p(), frame.p(), flags)

    public actual fun hwframeGetTransferBuffer(ctx: Long, frame: Long): Int =
        i("fk_hwframe_get_transfer_buffer", ctx.p(), frame.p())

    public actual fun hwframeTransferData(dst: Long, src: Long, flags: Int): Int =
        i("fk_hwframe_transfer_data", dst.p(), src.p(), flags)

    public actual fun hwframeMap(dst: Long, src: Long, flags: Int): Int =
        i("fk_hwframe_map", dst.p(), src.p(), flags)

    public actual fun hwframeTransferFormatCount(ctx: Long, direction: Int): Int =
        i("fk_hwframe_transfer_format_count", ctx.p(), direction)

    public actual fun hwframeTransferFormatAt(ctx: Long, direction: Int, index: Int): Int =
        i("fk_hwframe_transfer_format_at", ctx.p(), direction, index)

    public actual fun hwframeCtxCreateDerived(
        format: Int,
        derivedDevice: Long,
        sourceFrames: Long,
        flags: Int,
    ): Long = i(
        "fk_hwframe_ctx_create_derived",
        format,
        derivedDevice.p(),
        sourceFrames.p(),
        flags,
    ).handle()

    public actual fun hwdeviceConstraints(ref: Long): Long =
        i("fk_hwdevice_constraints", ref.p()).handle()

    public actual fun hwdeviceConstraintsGetInt(constraints: Long, field: Int): Int =
        i("fk_hwdevice_constraints_get_int", constraints.p(), field)

    public actual fun hwdeviceConstraintsFormatCount(constraints: Long, which: Int): Int =
        i("fk_hwdevice_constraints_format_count", constraints.p(), which)

    public actual fun hwdeviceConstraintsFormatAt(
        constraints: Long,
        which: Int,
        index: Int,
    ): Int = i("fk_hwdevice_constraints_format_at", constraints.p(), which, index)

    public actual fun hwdeviceConstraintsFree(constraints: Long): Unit =
        unit("fk_hwdevice_constraints_free", constraints.p())

    public actual fun frameSetHwFramesCtx(frame: Long, ref: Long): Int =
        i("fk_frame_set_hw_frames_ctx", frame.p(), ref.p())

    public actual fun frameGetHwFramesCtx(frame: Long): Long =
        i("fk_frame_get_hw_frames_ctx", frame.p()).handle()

    public actual fun avctxSetHwDeviceCtx(ctx: Long, ref: Long): Int =
        i("fk_avctx_set_hw_device_ctx", ctx.p(), ref.p())

    public actual fun avctxGetHwDeviceCtx(ctx: Long): Long =
        i("fk_avctx_get_hw_device_ctx", ctx.p()).handle()

    public actual fun avctxSetHwFramesCtx(ctx: Long, ref: Long): Int =
        i("fk_avctx_set_hw_frames_ctx", ctx.p(), ref.p())

    public actual fun avctxGetHwFramesCtx(ctx: Long): Long =
        i("fk_avctx_get_hw_frames_ctx", ctx.p()).handle()

    // ==================== P2: libavcodec subtitles ====================

    public actual fun subtitleAlloc(): Long = i("fk_subtitle_alloc").handle()
    public actual fun subtitleFree(subtitle: Long): Unit =
        unit("fk_subtitle_free", subtitle.p())

    public actual fun subtitleClear(subtitle: Long): Unit =
        unit("fk_subtitle_clear", subtitle.p())

    public actual fun subtitleDecode(
        avctx: Long,
        packet: Long,
        subtitle: Long,
        got: IntArray,
    ): Int {
        val pointer = WebGlue.alloc(4)
        try {
            val result = i("fk_subtitle_decode", avctx.p(), packet.p(), subtitle.p(), pointer)
            if (got.isNotEmpty()) got[0] = WebGlue.readInt(pointer)
            return result
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun subtitleEncode(avctx: Long, subtitle: Long, out: ByteArray): Int {
        if (out.isEmpty()) return i("fk_subtitle_encode", avctx.p(), subtitle.p(), 0, 0)
        val pointer = WebGlue.alloc(out.size)
        try {
            val result = i("fk_subtitle_encode", avctx.p(), subtitle.p(), pointer, out.size)
            if (result > 0) WebGlue.readBytes(pointer, result).copyInto(out)
            return result
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun subtitleGetInt(subtitle: Long, field: Int): Int =
        i("fk_subtitle_get_int", subtitle.p(), field)

    public actual fun subtitleSetInt(subtitle: Long, field: Int, value: Int): Unit =
        unit("fk_subtitle_set_int", subtitle.p(), field, value)

    public actual fun subtitleGetPts(subtitle: Long): Long =
        d("fk_subtitle_get_pts", subtitle.p()).toLong()

    public actual fun subtitleSetPts(subtitle: Long, pts: Long): Unit =
        dd("fk_subtitle_set_pts", subtitle.p().toDouble(), pts.toDouble()).let { }

    public actual fun subtitleRectCount(subtitle: Long): Int =
        i("fk_subtitle_rect_count", subtitle.p())

    public actual fun subtitleRectText(subtitle: Long, index: Int): String? =
        WebGlue.readString(i("fk_subtitle_rect_text", subtitle.p(), index))

    public actual fun subtitleRectAss(subtitle: Long, index: Int): String? =
        WebGlue.readString(i("fk_subtitle_rect_ass", subtitle.p(), index))

    public actual fun subtitleRectGetInt(subtitle: Long, index: Int, field: Int): Int =
        i("fk_subtitle_rect_get_int", subtitle.p(), index, field)

    public actual fun subtitleRectLinesize(subtitle: Long, index: Int, plane: Int): Int =
        i("fk_subtitle_rect_get_linesize", subtitle.p(), index, plane)

    public actual fun subtitleRectCopyData(
        subtitle: Long,
        index: Int,
        plane: Int,
        out: ByteArray,
    ): Int {
        if (out.isEmpty()) {
            return i("fk_subtitle_rect_copy_data", subtitle.p(), index, plane, 0, 0)
        }
        val pointer = WebGlue.alloc(out.size)
        try {
            val result = i(
                "fk_subtitle_rect_copy_data",
                subtitle.p(),
                index,
                plane,
                pointer,
                out.size,
            )
            if (result > 0) WebGlue.readBytes(pointer, result).copyInto(out)
            return result
        } finally {
            WebGlue.free(pointer)
        }
    }

    public actual fun subtitleAddRect(
        subtitle: Long,
        type: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ): Int = i("fk_subtitle_add_rect", subtitle.p(), type, x, y, w, h)

    public actual fun subtitleRectSetText(subtitle: Long, index: Int, text: String?): Int =
        if (text == null) {
            i("fk_subtitle_rect_set_text", subtitle.p(), index, 0)
        } else {
            withString(text) { t -> i("fk_subtitle_rect_set_text", subtitle.p(), index, t) }
        }

    public actual fun subtitleRectSetAss(subtitle: Long, index: Int, ass: String?): Int =
        if (ass == null) {
            i("fk_subtitle_rect_set_ass", subtitle.p(), index, 0)
        } else {
            withString(ass) { t -> i("fk_subtitle_rect_set_ass", subtitle.p(), index, t) }
        }

    // ==================== P2: libavformat programs, chapters, stream groups ====================

    public actual fun formatNbPrograms(ctx: Long): Int = i("fk_format_nb_programs", ctx.p())
    public actual fun formatGetProgram(ctx: Long, index: Int): Long =
        i("fk_format_get_program", ctx.p(), index).handle()

    public actual fun formatNbChapters(ctx: Long): Int = i("fk_format_nb_chapters", ctx.p())
    public actual fun formatGetChapter(ctx: Long, index: Int): Long =
        i("fk_format_get_chapter", ctx.p(), index).handle()

    public actual fun formatNbStreamGroups(ctx: Long): Int =
        i("fk_format_nb_stream_groups", ctx.p())

    public actual fun formatGetStreamGroup(ctx: Long, index: Int): Long =
        i("fk_format_get_stream_group", ctx.p(), index).handle()

    public actual fun formatNewProgram(ctx: Long, id: Int): Long =
        i("fk_format_new_program", ctx.p(), id).handle()

    public actual fun formatProgramAddStreamIndex(
        ctx: Long,
        programId: Int,
        streamIndex: Int,
    ): Int = i("fk_format_program_add_stream_index", ctx.p(), programId, streamIndex)

    public actual fun formatFindProgramFromStream(
        ctx: Long,
        last: Long,
        streamIndex: Int,
    ): Long = i("fk_format_find_program_from_stream", ctx.p(), last.p(), streamIndex).handle()

    public actual fun formatProgramCopy(
        dst: Long,
        src: Long,
        programId: Int,
        flags: Int,
    ): Int = i("fk_format_program_copy", dst.p(), src.p(), programId, flags)

    public actual fun formatStreamGroupCreate(ctx: Long, type: Int, dict: Long): Long =
        i("fk_format_stream_group_create", ctx.p(), type, dict.p()).handle()

    public actual fun streamGroupAddStream(group: Long, stream: Long): Int =
        i("fk_stream_group_add_stream", group.p(), stream.p())

    public actual fun streamGroupAddStreamGroup(group: Long, child: Long): Int =
        i("fk_stream_group_add_stream_group", group.p(), child.p())

    public actual fun streamGroupName(type: Int): String? =
        WebGlue.readString(i("fk_stream_group_name", type))

    public actual fun streamGroupGetInt(group: Long, field: Int): Int =
        i("fk_stream_group_get_int", group.p(), field)

    public actual fun streamGroupSetInt(group: Long, field: Int, value: Int): Int =
        i("fk_stream_group_set_int", group.p(), field, value)

    public actual fun streamGroupGetId(group: Long): Long =
        d("fk_stream_group_get_id", group.p()).toLong()

    public actual fun streamGroupSetId(group: Long, value: Long): Int =
        dd("fk_stream_group_set_id", group.p().toDouble(), value.toDouble()).toInt()

    public actual fun streamGroupMetadataCount(group: Long): Int =
        i("fk_stream_group_metadata_count", group.p())

    public actual fun streamGroupMetadataKeyAt(group: Long, index: Int): String? =
        WebGlue.readString(i("fk_stream_group_metadata_key_at", group.p(), index))

    public actual fun streamGroupMetadataValueAt(group: Long, index: Int): String? =
        WebGlue.readString(i("fk_stream_group_metadata_value_at", group.p(), index))

    public actual fun streamGroupMetadataGet(group: Long, key: String): String? =
        withString(key) { k -> WebGlue.readString(i("fk_stream_group_metadata_get", group.p(), k)) }

    public actual fun streamGroupMetadataSet(group: Long, key: String, value: String?): Int =
        withString(key) { k ->
            if (value == null) {
                i("fk_stream_group_metadata_set", group.p(), k, 0)
            } else {
                withString(value) { v -> i("fk_stream_group_metadata_set", group.p(), k, v) }
            }
        }

    public actual fun streamGroupEntryType(group: Long, index: Int): Int =
        i("fk_stream_group_entry_type", group.p(), index)

    public actual fun streamGroupEntryStream(group: Long, index: Int): Long =
        i("fk_stream_group_entry_stream", group.p(), index).handle()

    public actual fun streamGroupEntryGroup(group: Long, index: Int): Long =
        i("fk_stream_group_entry_group", group.p(), index).handle()

    public actual fun programGetInt(program: Long, field: Int): Int =
        i("fk_program_get_int", program.p(), field)

    public actual fun programSetInt(program: Long, field: Int, value: Int): Int =
        i("fk_program_set_int", program.p(), field, value)

    public actual fun programGetInt64(program: Long, field: Int): Long =
        d("fk_program_get_int64", program.p(), field).toLong()

    public actual fun programStreamCount(program: Long): Int =
        i("fk_program_stream_count", program.p())

    public actual fun programStreamIndexAt(program: Long, index: Int): Int =
        i("fk_program_stream_index_at", program.p(), index)

    public actual fun programMetadataCount(program: Long): Int =
        i("fk_program_metadata_count", program.p())

    public actual fun programMetadataKeyAt(program: Long, index: Int): String? =
        WebGlue.readString(i("fk_program_metadata_key_at", program.p(), index))

    public actual fun programMetadataValueAt(program: Long, index: Int): String? =
        WebGlue.readString(i("fk_program_metadata_value_at", program.p(), index))

    public actual fun programMetadataGet(program: Long, key: String): String? =
        withString(key) { k -> WebGlue.readString(i("fk_program_metadata_get", program.p(), k)) }

    public actual fun programMetadataSet(program: Long, key: String, value: String?): Int =
        withString(key) { k ->
            if (value == null) {
                i("fk_program_metadata_set", program.p(), k, 0)
            } else {
                withString(value) { v -> i("fk_program_metadata_set", program.p(), k, v) }
            }
        }

    public actual fun chapterGetId(chapter: Long): Long =
        d("fk_chapter_get_id", chapter.p()).toLong()

    public actual fun chapterTimeBase(chapter: Long): Long =
        readTwoInts("fk_chapter_get_time_base", chapter.p())

    public actual fun chapterGetStart(chapter: Long): Long =
        d("fk_chapter_get_start", chapter.p()).toLong()

    public actual fun chapterGetEnd(chapter: Long): Long =
        d("fk_chapter_get_end", chapter.p()).toLong()

    public actual fun chapterMetadataCount(chapter: Long): Int =
        i("fk_chapter_metadata_count", chapter.p())

    public actual fun chapterMetadataKeyAt(chapter: Long, index: Int): String? =
        WebGlue.readString(i("fk_chapter_metadata_key_at", chapter.p(), index))

    public actual fun chapterMetadataValueAt(chapter: Long, index: Int): String? =
        WebGlue.readString(i("fk_chapter_metadata_value_at", chapter.p(), index))

    public actual fun chapterMetadataGet(chapter: Long, key: String): String? =
        withString(key) { k -> WebGlue.readString(i("fk_chapter_metadata_get", chapter.p(), k)) }

    public actual fun chapterMetadataSet(chapter: Long, key: String, value: String?): Int =
        withString(key) { k ->
            if (value == null) {
                i("fk_chapter_metadata_set", chapter.p(), k, 0)
            } else {
                withString(value) { v -> i("fk_chapter_metadata_set", chapter.p(), k, v) }
            }
        }
}
