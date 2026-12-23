/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avformat

import cn.enaium.ffmpeg.avcodec.AvCodec
import cn.enaium.ffmpeg.avcodec.AvCodecParameters
import cn.enaium.ffmpeg.avcodec.AvPacket
import cn.enaium.ffmpeg.avutil.AvDictionary
import cn.enaium.ffmpeg.avutil.AvError
import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.avutil.AvRational
import cn.enaium.ffmpeg.avutil.AvVersion
import cn.enaium.ffmpeg.native.FFmpegNative

/** libavformat version and format lookup. */
public object AvFormat {
    public val version: Int get() = FFmpegNative.avformatVersion()
    public val versionString: String get() = AvVersion.toString(version)

    /** `av_find_input_format`, including devices registered by libavdevice. */
    public fun findInputFormat(name: String): AvInputFormat? =
        FFmpegNative.formatFindInputFormat(name).takeIf { it != 0L }?.let(::AvInputFormat)

    /** `av_guess_format` with a short name. */
    public fun findOutputFormat(name: String): AvOutputFormat? =
        FFmpegNative.formatFindOutputFormat(name).takeIf { it != 0L }?.let(::AvOutputFormat)

    /** `avformat_network_init`. Call once before using network protocols. */
    public fun networkInit() {
        AvError.check(FFmpegNative.formatNetworkInit(), "avformat_network_init")
    }

    /** `avformat_network_deinit`. */
    public fun networkDeinit() = FFmpegNative.formatNetworkDeinit()
}

/** An `AVInputFormat` descriptor owned by libavformat. */
public class AvInputFormat internal constructor(public val handle: Long) {
    public val name: String? get() = FFmpegNative.inputFormatName(handle)
}

/** An `AVOutputFormat` descriptor owned by libavformat. */
public class AvOutputFormat internal constructor(public val handle: Long) {
    public val name: String? get() = FFmpegNative.outputFormatName(handle)
}

/** `AVStream`. Owned by its [AvFormatContext]; do not free. */
public class AvStream internal constructor(
    public val handle: Long,
    public val context: AvFormatContext,
) {
    public val index: Int get() = FFmpegNative.streamIndex(handle)

    public var timeBase: AvRational
        get() {
            val packed = FFmpegNative.streamTimeBase(handle)
            return AvRational((packed shr 32).toInt(), packed.toInt())
        }
        set(value) { FFmpegNative.streamSetTimeBase(handle, value.numerator, value.denominator) }
    public val duration: Long get() = FFmpegNative.streamDuration(handle)

    public val averageFrameRate: AvRational
        get() {
            val packed = FFmpegNative.streamAvgFrameRate(handle)
            return AvRational((packed shr 32).toInt(), packed.toInt())
        }

    /** Views the stream's codec parameters; [close] on the view does not free them. */
    public val codecParameters: AvCodecParameters
        get() = AvCodecParameters.borrowed(FFmpegNative.streamCodecpar(handle))

    /** Copies [parameters] into the stream (`avcodec_parameters_copy`). */
    public fun setCodecParameters(parameters: AvCodecParameters) {
        AvError.check(
            FFmpegNative.streamSetCodecpar(handle, parameters.handle),
            "avcodec_parameters_copy(stream)",
        )
    }

    public fun metadata(): Map<String, String> =
        buildMap {
            val count = FFmpegNative.streamMetadataCount(handle)
            for (index in 0 until count) {
                val key = FFmpegNative.streamMetadataKeyAt(handle, index) ?: continue
                put(key, FFmpegNative.streamMetadataValueAt(handle, index).orEmpty())
            }
        }

    public fun metadata(key: String): String? = FFmpegNative.streamMetadataGet(handle, key)

    public fun setMetadata(key: String, value: String?) {
        AvError.check(FFmpegNative.streamMetadataSet(handle, key, value), "av_dict_set(stream)")
    }
}

/** `AVSEEK_FLAG_*`. */
public object AvSeekFlag {
    public const val BACKWARD: Int = 1
    public const val BYTE: Int = 2
    public const val ANY: Int = 4
    public const val FRAME: Int = 8
}

/**
 * `AVFormatContext`: an input demuxer or an output muxer.
 *
 * Input: [openInput] -> [findStreamInfo] -> [readFrame] -> [close].
 * Output: [createOutput] -> [newStream] -> [writeHeader] -> [writePacket] ->
 * [writeTrailer] -> [close].
 */
public class AvFormatContext private constructor(
    handle: Long,
    private val output: Boolean,
) : AutoCloseable {
    public var handle: Long = handle
        private set

    public val isOutput: Boolean get() = output
    public val isOpen: Boolean get() = handle != 0L

    public fun setOption(name: String, value: String) {
        AvError.check(FFmpegNative.optSet(handle, name, value), "av_opt_set($name)")
    }

    public fun option(name: String): String? = FFmpegNative.optGet(handle, name)

    public fun setOption(name: String, value: Long) {
        AvError.check(FFmpegNative.optSetInt(handle, name, value), "av_opt_set_int($name)")
    }

    public fun optionInt(name: String, fallback: Long = 0L): Long =
        FFmpegNative.optGetInt(handle, name, fallback)

    public fun setOption(name: String, value: Double) {
        AvError.check(FFmpegNative.optSetDouble(handle, name, value), "av_opt_set_double($name)")
    }

    public fun optionDouble(name: String, fallback: Double = 0.0): Double =
        FFmpegNative.optGetDouble(handle, name, fallback)

    public val formatName: String? get() = FFmpegNative.formatName(handle)
    public val startTime: Long get() = FFmpegNative.formatStartTime(handle)
    public val duration: Long get() = FFmpegNative.formatDuration(handle)

    public val streams: List<AvStream>
        get() = (0 until FFmpegNative.formatNbStreams(handle)).mapNotNull { index ->
            FFmpegNative.formatGetStream(handle, index)
                .takeIf { it != 0L }
                ?.let { AvStream(it, this) }
        }

    public val programs: List<AvProgram>
        get() = (0 until FFmpegNative.formatNbPrograms(handle)).mapNotNull { index ->
            FFmpegNative.formatGetProgram(handle, index)
                .takeIf { it != 0L }
                ?.let { AvProgram(it, this) }
        }

    public val chapters: List<AvChapter>
        get() = (0 until FFmpegNative.formatNbChapters(handle)).mapNotNull { index ->
            FFmpegNative.formatGetChapter(handle, index)
                .takeIf { it != 0L }
                ?.let { AvChapter(it, this) }
        }

    public val streamGroups: List<AvStreamGroup>
        get() = (0 until FFmpegNative.formatNbStreamGroups(handle)).mapNotNull { index ->
            FFmpegNative.formatGetStreamGroup(handle, index)
                .takeIf { it != 0L }
                ?.let { AvStreamGroup(it, this) }
        }

    /** Creates a new output stream; [codec] may be null. */
    public fun newStream(codec: AvCodec? = null): AvStream {
        check(output) { "newStream() is only valid on an output context" }
        val stream = FFmpegNative.formatNewStream(handle, codec?.handle ?: 0L)
        if (stream == 0L) throw AvException("avformat_new_stream failed")
        return AvStream(stream, this)
    }

    /** `av_new_program`; the program is owned by this format context. */
    public fun newProgram(id: Int): AvProgram {
        val program = FFmpegNative.formatNewProgram(handle, id)
        if (program == 0L) throw AvException("av_new_program failed", FFmpegNative.lastError())
        return AvProgram(program, this)
    }

    /** `av_program_add_stream_index2`. */
    public fun addProgramStreamIndex(programId: Int, streamIndex: Int) {
        AvError.check(
            FFmpegNative.formatProgramAddStreamIndex(handle, programId, streamIndex),
            "av_program_add_stream_index2",
        )
    }

    /** `av_find_program_from_stream`. */
    public fun findProgramFromStream(streamIndex: Int, last: AvProgram? = null): AvProgram? {
        val program = FFmpegNative.formatFindProgramFromStream(handle, last?.handle ?: 0L, streamIndex)
        return program.takeIf { it != 0L }?.let { AvProgram(it, this) }
    }

    /** `av_program_copy`; copies the matching program from [source]. */
    public fun copyProgramFrom(source: AvFormatContext, programId: Int, flags: Int = 0) {
        AvError.check(
            FFmpegNative.formatProgramCopy(handle, source.handle, programId, flags),
            "av_program_copy",
        )
    }

    /** `avformat_stream_group_create`; the group is owned by this context. */
    public fun newStreamGroup(
        type: Int = AvStreamGroupParamsType.TILE_GRID,
        options: AvDictionary? = null,
    ): AvStreamGroup {
        val group = FFmpegNative.formatStreamGroupCreate(handle, type, options?.handle ?: 0L)
        if (group == 0L) {
            throw AvException("avformat_stream_group_create failed", FFmpegNative.lastError())
        }
        return AvStreamGroup(group, this)
    }

    /** `avformat_find_stream_info`; input only. */
    public fun findStreamInfo(options: AvDictionary? = null) {
        check(!output) { "findStreamInfo() is only valid on an input context" }
        AvError.check(
            FFmpegNative.inputFindStreamInfo(handle, options?.handle ?: 0L),
            "avformat_find_stream_info",
        )
    }

    /** Reads the next packet; returns `false` on `AVERROR_EOF`. */
    public fun readFrame(packet: AvPacket): Boolean {
        check(!output) { "readFrame() is only valid on an input context" }
        val result = FFmpegNative.inputReadFrame(handle, packet.handle)
        if (result == AvError.EOF) return false
        AvError.check(result, "av_read_frame")
        return true
    }

    /** `av_seek_frame`; input only. */
    public fun seek(streamIndex: Int, timestamp: Long, flags: Int = AvSeekFlag.BACKWARD) {
        check(!output) { "seek() is only valid on an input context" }
        AvError.check(
            FFmpegNative.inputSeek(handle, streamIndex, timestamp, flags),
            "av_seek_frame",
        )
    }

    /** `avformat_seek_file`; seeks to a timestamp range. */
    public fun seekFile(
        streamIndex: Int,
        minTimestamp: Long,
        timestamp: Long,
        maxTimestamp: Long,
        flags: Int = AvSeekFlag.BACKWARD,
    ) {
        check(!output) { "seekFile() is only valid on an input context" }
        AvError.check(
            FFmpegNative.formatSeekFile(
                handle,
                streamIndex,
                minTimestamp,
                timestamp,
                maxTimestamp,
                flags,
            ),
            "avformat_seek_file",
        )
    }

    /** `avformat_find_best_stream`. */
    public fun findBestStream(
        mediaType: Int,
        wantedStream: Int = -1,
        relatedStream: Int = -1,
    ): AvStream? {
        val index = FFmpegNative.formatFindBestStream(handle, mediaType, wantedStream, relatedStream)
        return if (index < 0) null else streams.getOrNull(index)
    }

    /** `avformat_flush`. */
    public fun flush() {
        AvError.check(FFmpegNative.formatFlush(handle), "avformat_flush")
    }

    public fun metadata(): Map<String, String> =
        buildMap {
            val count = FFmpegNative.formatMetadataCount(handle)
            for (index in 0 until count) {
                val key = FFmpegNative.formatMetadataKeyAt(handle, index) ?: continue
                put(key, FFmpegNative.formatMetadataValueAt(handle, index).orEmpty())
            }
        }

    public fun metadata(key: String): String? = FFmpegNative.formatMetadataGet(handle, key)

    public fun setMetadata(key: String, value: String?) {
        AvError.check(FFmpegNative.formatMetadataSet(handle, key, value), "av_dict_set(format)")
    }

    /** `avformat_write_header`; output only. */
    public fun writeHeader(options: AvDictionary? = null) {
        check(output) { "writeHeader() is only valid on an output context" }
        AvError.check(
            FFmpegNative.outputWriteHeader(handle, options?.handle ?: 0L),
            "avformat_write_header",
        )
    }

    /**
     * Writes an interleaved packet (`av_interleaved_write_frame`); output only.
     * The packet is consumed by the muxer.
     */
    public fun writePacket(packet: AvPacket) {
        check(output) { "writePacket() is only valid on an output context" }
        AvError.check(
            FFmpegNative.outputWritePacket(handle, packet.handle),
            "av_interleaved_write_frame",
        )
    }

    /** Writes a packet with `av_write_frame` (no interleaving). */
    public fun writeFrame(packet: AvPacket) {
        check(output) { "writeFrame() is only valid on an output context" }
        AvError.check(
            FFmpegNative.outputWriteFrame(handle, packet.handle),
            "av_write_frame",
        )
    }

    /** `av_write_trailer`; output only. */
    public fun writeTrailer() {
        check(output) { "writeTrailer() is only valid on an output context" }
        AvError.check(FFmpegNative.outputWriteTrailer(handle), "av_write_trailer")
    }

    override fun close() {
        if (handle != 0L) {
            if (output) {
                FFmpegNative.outputClose(handle)
            } else {
                FFmpegNative.inputClose(handle)
            }
            handle = 0L
        }
    }

    public companion object {
        /** Opens a local file or URL for demuxing, probing the input format. */
        public fun openInput(url: String, options: AvDictionary? = null): AvFormatContext {
            val handle = FFmpegNative.inputOpen(url, options?.handle ?: 0L)
            if (handle == 0L) {
                throw AvException(
                    "avformat_open_input('$url') failed",
                    FFmpegNative.lastError(),
                )
            }
            return AvFormatContext(handle, output = false)
        }

        /**
         * Opens a local file or URL with an explicit demuxer short name.
         * Content probing misdetects short MPEG-TS files as MPEG-PS, so
         * container-aware callers should pass the format they know.
         */
        public fun openInput(
            url: String,
            formatName: String,
            options: AvDictionary? = null,
        ): AvFormatContext {
            val handle = FFmpegNative.inputOpenFormat(
                url,
                formatName,
                options?.handle ?: 0L,
            )
            if (handle == 0L) {
                throw AvException(
                    "avformat_open_input('$url', format='$formatName') failed",
                    FFmpegNative.lastError(),
                )
            }
            return AvFormatContext(handle, output = false)
        }

        /**
         * Opens a demuxer using a caller-supplied [AvioContext] instead of a
         * path or URL. [formatName] is an optional demuxer short name such as
         * `mpegts` or `matroska`. The caller must close this format context
         * before closing [avio].
         */
        public fun openInput(
            avio: AvioContext,
            formatName: String? = null,
            options: AvDictionary? = null,
        ): AvFormatContext {
            if (!avio.isOpen) throw AvException("AvioContext is closed")
            val handle = FFmpegNative.inputOpenAvio(
                avio.handle,
                formatName,
                options?.handle ?: 0L,
            )
            if (handle == 0L) {
                throw AvException(
                    "avformat_open_input(avio, format='$formatName') failed",
                    FFmpegNative.lastError(),
                )
            }
            return AvFormatContext(handle, output = false)
        }

        /**
         * Allocates an output context and opens its IO. [formatName] is a
         * muxer short name such as `mp4`, `mpegts` or `matroska`.
         */
        public fun createOutput(
            formatName: String,
            filename: String,
        ): AvFormatContext {
            val handle = FFmpegNative.outputOpen(formatName, filename)
            if (handle == 0L) {
                throw AvException(
                    "avformat_alloc_output_context2('$formatName', '$filename') failed",
                    FFmpegNative.lastError(),
                )
            }
            return AvFormatContext(handle, output = true)
        }

        /**
         * Creates a muxer using a caller-supplied output [AvioContext]
         * instead of a filename. [formatName] is a muxer short name such as
         * `mp4`, `mpegts` or `matroska`. The caller must close this format
         * context before closing [avio].
         */
        public fun createOutput(
            formatName: String,
            avio: AvioContext,
        ): AvFormatContext {
            if (!avio.isOpen) throw AvException("AvioContext is closed")
            val handle = FFmpegNative.outputOpenAvio(formatName, avio.handle)
            if (handle == 0L) {
                throw AvException(
                    "avformat_alloc_output_context2('$formatName', avio) failed",
                    FFmpegNative.lastError(),
                )
            }
            return AvFormatContext(handle, output = true)
        }
    }
}
