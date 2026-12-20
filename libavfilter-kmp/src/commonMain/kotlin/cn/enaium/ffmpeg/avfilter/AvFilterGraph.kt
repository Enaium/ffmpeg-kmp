/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avfilter

import cn.enaium.ffmpeg.avutil.AvChannelLayout
import cn.enaium.ffmpeg.avutil.AvError
import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.avutil.AvFrame
import cn.enaium.ffmpeg.avutil.AvRational
import cn.enaium.ffmpeg.avutil.AvVersion
import cn.enaium.ffmpeg.native.FFmpegNative

/** libavfilter version and filter lookup. */
public object AvFilter {
    public val version: Int get() = FFmpegNative.avfilterVersion()
    public val versionString: String get() = AvVersion.toString(version)

    public fun find(name: String): AvFilterInfo? =
        FFmpegNative.filterFindByName(name).takeIf { it != 0L }?.let { AvFilterInfo(it, name) }

    public fun all(): List<AvFilterInfo> =
        (0 until FFmpegNative.filterCount()).mapNotNull { index ->
            FFmpegNative.filterNameAt(index)?.let { name ->
                val handle = FFmpegNative.filterFindByName(name)
                if (handle == 0L) null else AvFilterInfo(handle, name)
            }
        }
}

/** A filter descriptor returned by [AvFilter.find] / [AvFilter.all]. */
public class AvFilterInfo internal constructor(
    public val handle: Long,
    public val name: String,
) {
    public val description: String? get() = FFmpegNative.filterDescription(handle)
}

/** `AV_BUFFERSRC_FLAG_*`. */
public object AvBuffersrcFlag {
    public const val NO_CHECK_FORMAT: Int = 1
    public const val PUSH: Int = 4
    public const val KEEP_REF: Int = 8
}

/** `AV_BUFFERSINK_FLAG_*`. */
public object AvBuffersinkFlag {
    public const val PEEK: Int = 1
    public const val NO_REQUEST: Int = 2
}

/**
 * A filter instance inside an [AvFilterGraph].
 *
 * Filters are owned by the graph; do not close them individually.
 */
public class AvFilterContext internal constructor(
    public val handle: Long,
    public val graph: AvFilterGraph,
) {
    public val instanceName: String get() = graph.instanceNameOf(this)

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
}

/**
 * `AVFilterGraph`.
 *
 * Typical source/sink graph:
 * ```
 * AvFilterGraph.create().use { graph ->
 *     val src = graph.createFilter("color", "src", "c=red:s=32x32:r=1")
 *     val sink = graph.createFilter("buffersink", "sink")
 *     graph.link(src, 0, sink, 0)
 *     graph.configure()
 *     val frame = graph.getFrame(sink)
 * }
 * ```
 * For pushed frames, create a `buffer` source, call [addFrame], and drain with
 * [getFrame] on the sink.
 */
public class AvFilterGraph private constructor(handle: Long) : AutoCloseable {
    public var handle: Long = handle
        private set

    private val names = mutableMapOf<Long, String>()

    public fun createFilter(
        name: String,
        instanceName: String,
        args: String? = null,
    ): AvFilterContext {
        val filter = FFmpegNative.graphCreateFilter(handle, name, instanceName, args)
        if (filter == 0L) {
            throw AvException(
                "avfilter_graph_create_filter('$name' as '$instanceName') failed",
                FFmpegNative.lastError(),
            )
        }
        names[filter] = instanceName
        return AvFilterContext(filter, this)
    }

    public fun link(src: AvFilterContext, srcPad: Int, dst: AvFilterContext, dstPad: Int) {
        AvError.check(
            FFmpegNative.graphLink(src.handle, srcPad, dst.handle, dstPad),
            "avfilter_link",
        )
    }

    public fun configure() {
        AvError.check(FFmpegNative.graphConfig(handle), "avfilter_graph_config")
    }

    /** Parses and creates a complete filtergraph string with `avfilter_graph_parse_ptr`. */
    public fun parse(filters: String) {
        AvError.check(FFmpegNative.graphParse(handle, filters), "avfilter_graph_parse_ptr")
    }

    /** Returns an existing filter instance by instance name. */
    public fun getFilter(name: String): AvFilterContext? =
        FFmpegNative.graphGetFilter(handle, name).takeIf { it != 0L }
            ?.also { names[it] = name }
            ?.let { AvFilterContext(it, this) }

    public fun dump(): String = FFmpegNative.graphDump(handle).orEmpty()

    /** Parses a filtergraph segment without creating filters yet. */
    public fun createSegment(filters: String): AvFilterGraphSegment {
        val segment = FFmpegNative.graphSegmentParse(handle, filters)
        if (segment == 0L) {
            throw AvException("avfilter_graph_segment_parse failed", FFmpegNative.lastError())
        }
        return AvFilterGraphSegment(segment)
    }

    /** Pushes a frame into a `buffer` source; the frame stays owned by the caller. */
    public fun addFrame(src: AvFilterContext, frame: AvFrame) {
        AvError.check(
            FFmpegNative.buffersrcAddFrame(src.handle, frame.handle),
            "av_buffersrc_add_frame_flags",
        )
    }

    /** Pushes with explicit `AV_BUFFERSRC_FLAG_*` flags. */
    public fun addFrameFlags(src: AvFilterContext, frame: AvFrame?, flags: Int) {
        AvError.check(
            FFmpegNative.buffersrcAddFrameFlags(src.handle, frame?.handle ?: 0L, flags),
            "av_buffersrc_add_frame_flags",
        )
    }

    /** Sends EOF to a `buffer` source. */
    public fun flush(src: AvFilterContext) = addFrameFlags(src, null, AvBuffersrcFlag.PUSH)

    /** Pulls one frame from a `buffersink`; returns `null` on `EAGAIN`/`EOF`. */
    public fun getFrame(sink: AvFilterContext): AvFrame? = getFrame(sink, 0)

    /** Pulls one frame with `AV_BUFFERSINK_FLAG_*` flags. */
    public fun getFrame(sink: AvFilterContext, flags: Int): AvFrame? {
        val frame = AvFrame.create()
        val result = if (flags == 0) {
            FFmpegNative.buffersinkGetFrame(sink.handle, frame.handle)
        } else {
            FFmpegNative.buffersinkGetFrameFlags(sink.handle, frame.handle, flags)
        }
        if (result == AvError.EAGAIN || result == AvError.EOF) {
            frame.close()
            return null
        }
        if (result < 0) {
            frame.close()
            AvError.check(result, "av_buffersink_get_frame")
        }
        return frame
    }

    /** Pulls exactly [samples] audio samples when available. */
    public fun getSamples(sink: AvFilterContext, samples: Int): AvFrame? {
        require(samples > 0) { "samples must be positive" }
        val frame = AvFrame.create()
        val result = FFmpegNative.buffersinkGetSamples(sink.handle, frame.handle, samples)
        if (result == AvError.EAGAIN || result == AvError.EOF) {
            frame.close()
            return null
        }
        if (result < 0) {
            frame.close()
            AvError.check(result, "av_buffersink_get_samples")
        }
        return frame
    }

    public fun sinkMediaType(sink: AvFilterContext): Int =
        FFmpegNative.buffersinkMediaType(sink.handle)

    public fun sinkFormat(sink: AvFilterContext): Int =
        FFmpegNative.buffersinkFormat(sink.handle)

    public fun sinkTimeBase(sink: AvFilterContext): AvRational =
        unpack(FFmpegNative.buffersinkTimeBase(sink.handle))

    public fun sinkFrameRate(sink: AvFilterContext): AvRational =
        unpack(FFmpegNative.buffersinkFrameRate(sink.handle))

    public fun sinkWidth(sink: AvFilterContext): Int =
        FFmpegNative.buffersinkWidth(sink.handle)

    public fun sinkHeight(sink: AvFilterContext): Int =
        FFmpegNative.buffersinkHeight(sink.handle)

    public fun sinkSampleRate(sink: AvFilterContext): Int =
        FFmpegNative.buffersinkSampleRate(sink.handle)

    public fun sinkChannels(sink: AvFilterContext): Int =
        FFmpegNative.buffersinkChannels(sink.handle)

    public fun sinkSampleAspectRatio(sink: AvFilterContext): AvRational =
        unpack(FFmpegNative.buffersinkSampleAspectRatio(sink.handle))

    public fun sinkChannelLayout(sink: AvFilterContext): AvChannelLayout? {
        val handle = FFmpegNative.buffersinkGetChLayout(sink.handle)
        return if (handle == 0L) null else AvChannelLayout.adopt(handle)
    }

    private fun unpack(packed: Long): AvRational =
        AvRational((packed shr 32).toInt(), packed.toInt())

    internal fun instanceNameOf(context: AvFilterContext): String =
        names[context.handle] ?: ""

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.graphFree(handle)
            handle = 0L
            names.clear()
        }
    }

    public companion object {
        public fun create(): AvFilterGraph {
            val handle = FFmpegNative.graphAlloc()
            if (handle == 0L) throw AvException("avfilter_graph_alloc failed")
            return AvFilterGraph(handle)
        }
    }
}

/**
 * An opaque `AVFilterGraphSegment` from [AvFilterGraph.createSegment].
 *
 * [link] and [apply] release FFmpeg's open `AVFilterInOut` pad lists; the
 * segment must therefore be self-contained (or filters can be retrieved with
 * [AvFilterGraph.getFilter] and linked manually via [AvFilterGraph.link]).
 */
public class AvFilterGraphSegment internal constructor(handle: Long) : AutoCloseable {
    public var handle: Long = handle
        private set

    public fun createFilters() {
        AvError.check(FFmpegNative.graphSegmentCreateFilters(handle), "avfilter_graph_segment_create_filters")
    }

    public fun applyOptions() {
        AvError.check(FFmpegNative.graphSegmentApplyOpts(handle), "avfilter_graph_segment_apply_opts")
    }

    public fun init() {
        AvError.check(FFmpegNative.graphSegmentInit(handle), "avfilter_graph_segment_init")
    }

    public fun link() {
        AvError.check(FFmpegNative.graphSegmentLink(handle), "avfilter_graph_segment_link")
    }

    public fun apply() {
        AvError.check(FFmpegNative.graphSegmentApply(handle), "avfilter_graph_segment_apply")
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.graphSegmentFree(handle)
            handle = 0L
        }
    }
}
