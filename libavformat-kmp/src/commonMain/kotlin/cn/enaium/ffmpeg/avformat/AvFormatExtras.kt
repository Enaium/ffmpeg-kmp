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
import cn.enaium.ffmpeg.avutil.AvRational
import cn.enaium.ffmpeg.native.FFmpegNative

/** `AVStreamGroupParamsType` values. */
public object AvStreamGroupParamsType {
    public const val NONE: Int = 0
    public const val IAMF_AUDIO_ELEMENT: Int = 1
    public const val IAMF_MIX_PRESENTATION: Int = 2
    public const val TILE_GRID: Int = 3
    public const val LCEVC: Int = 4
    public const val TREF: Int = 5
    public const val DOLBY_VISION: Int = 6
    public const val GAIN_MAP: Int = 7
    public const val ALPHA: Int = 8
}

/** `AVStreamGroupEntryType` values. */
public object AvStreamGroupEntryType {
    public const val STREAM: Int = 0
    public const val STREAM_GROUP: Int = 1
}

/** `AVFMT_PROGCOPY_*` flags for [AvFormatContext.copyProgramFrom]. */
public object AvProgramCopyFlag {
    public const val MATCH_BY_ID: Int = 1
    public const val MATCH_BY_INDEX: Int = 2
    public const val OVERWRITE: Int = 256
}

/** `AVProgram` field ids for [AvProgram]. */
internal object AvProgramField {
    const val ID = 0
    const val FLAGS = 1
    const val DISCARD = 2
    const val PROGRAM_NUM = 3
    const val PMT_PID = 4
    const val PCR_PID = 5
    const val PMT_VERSION = 6
    const val PTS_WRAP_BEHAVIOR = 7
    const val START_TIME = 0
    const val END_TIME = 1
    const val PTS_WRAP_REFERENCE = 2
}

/** `AVStreamGroup` field ids for [AvStreamGroup]. */
internal object AvStreamGroupField {
    const val INDEX = 0
    const val TYPE = 1
    const val DISPOSITION = 2
    const val NB_ENTRIES = 3
}

/** One entry of [AvStreamGroup.entries]. */
public data class AvStreamGroupEntry(
    public val type: Int,
    public val streamIndex: Int = -1,
    public val groupIndex: Int = -1,
)

/** An `AVProgram` owned by its [AvFormatContext]. */
public class AvProgram internal constructor(
    public val handle: Long,
    public val context: AvFormatContext,
) {
    public var id: Int
        get() = FFmpegNative.programGetInt(handle, AvProgramField.ID)
        set(value) {
            AvError.check(FFmpegNative.programSetInt(handle, AvProgramField.ID, value), "AVProgram.id")
        }
    public var flags: Int
        get() = FFmpegNative.programGetInt(handle, AvProgramField.FLAGS)
        set(value) {
            AvError.check(FFmpegNative.programSetInt(handle, AvProgramField.FLAGS, value), "AVProgram.flags")
        }
    public var discard: Int
        get() = FFmpegNative.programGetInt(handle, AvProgramField.DISCARD)
        set(value) {
            AvError.check(
                FFmpegNative.programSetInt(handle, AvProgramField.DISCARD, value),
                "AVProgram.discard",
            )
        }

    public val programNum: Int get() = FFmpegNative.programGetInt(handle, AvProgramField.PROGRAM_NUM)
    public val pmtPid: Int get() = FFmpegNative.programGetInt(handle, AvProgramField.PMT_PID)
    public val pcrPid: Int get() = FFmpegNative.programGetInt(handle, AvProgramField.PCR_PID)
    public val pmtVersion: Int get() = FFmpegNative.programGetInt(handle, AvProgramField.PMT_VERSION)
    public val startTime: Long get() = FFmpegNative.programGetInt64(handle, AvProgramField.START_TIME)
    public val endTime: Long get() = FFmpegNative.programGetInt64(handle, AvProgramField.END_TIME)
    public val ptsWrapReference: Long
        get() = FFmpegNative.programGetInt64(handle, AvProgramField.PTS_WRAP_REFERENCE)
    public val ptsWrapBehavior: Int
        get() = FFmpegNative.programGetInt(handle, AvProgramField.PTS_WRAP_BEHAVIOR)

    public val streamIndexes: List<Int>
        get() = (0 until FFmpegNative.programStreamCount(handle)).map { index ->
            FFmpegNative.programStreamIndexAt(handle, index)
        }

    public fun metadata(): Map<String, String> = buildMap {
        for (index in 0 until FFmpegNative.programMetadataCount(handle)) {
            val key = FFmpegNative.programMetadataKeyAt(handle, index) ?: continue
            put(key, FFmpegNative.programMetadataValueAt(handle, index).orEmpty())
        }
    }

    public fun metadata(key: String): String? = FFmpegNative.programMetadataGet(handle, key)

    public fun setMetadata(key: String, value: String?) {
        AvError.check(
            FFmpegNative.programMetadataSet(handle, key, value),
            "av_dict_set(program)",
        )
    }
}

/** An `AVChapter` owned by its [AvFormatContext]. */
public class AvChapter internal constructor(
    public val handle: Long,
    public val context: AvFormatContext,
) {
    public val id: Long get() = FFmpegNative.chapterGetId(handle)
    public val timeBase: AvRational
        get() {
            val packed = FFmpegNative.chapterTimeBase(handle)
            return AvRational((packed shr 32).toInt(), packed.toInt())
        }
    public val start: Long get() = FFmpegNative.chapterGetStart(handle)
    public val end: Long get() = FFmpegNative.chapterGetEnd(handle)

    public fun metadata(): Map<String, String> = buildMap {
        for (index in 0 until FFmpegNative.chapterMetadataCount(handle)) {
            val key = FFmpegNative.chapterMetadataKeyAt(handle, index) ?: continue
            put(key, FFmpegNative.chapterMetadataValueAt(handle, index).orEmpty())
        }
    }

    public fun metadata(key: String): String? = FFmpegNative.chapterMetadataGet(handle, key)

    public fun setMetadata(key: String, value: String?) {
        AvError.check(
            FFmpegNative.chapterMetadataSet(handle, key, value),
            "av_dict_set(chapter)",
        )
    }
}

/** An `AVStreamGroup` owned by its [AvFormatContext]. */
public class AvStreamGroup internal constructor(
    public val handle: Long,
    public val context: AvFormatContext,
) {
    public val index: Int get() = FFmpegNative.streamGroupGetInt(handle, AvStreamGroupField.INDEX)
    public val type: Int get() = FFmpegNative.streamGroupGetInt(handle, AvStreamGroupField.TYPE)
    public var id: Long
        get() = FFmpegNative.streamGroupGetId(handle)
        set(value) {
            AvError.check(FFmpegNative.streamGroupSetId(handle, value), "AVStreamGroup.id")
        }
    public var disposition: Int
        get() = FFmpegNative.streamGroupGetInt(handle, AvStreamGroupField.DISPOSITION)
        set(value) {
            AvError.check(
                FFmpegNative.streamGroupSetInt(handle, AvStreamGroupField.DISPOSITION, value),
                "AVStreamGroup.disposition",
            )
        }
    public val nbEntries: Int
        get() = FFmpegNative.streamGroupGetInt(handle, AvStreamGroupField.NB_ENTRIES)

    public val entries: List<AvStreamGroupEntry>
        get() = (0 until nbEntries).mapNotNull { index ->
            val entryType = FFmpegNative.streamGroupEntryType(handle, index)
            if (entryType < 0) return@mapNotNull null
            val streamPtr = FFmpegNative.streamGroupEntryStream(handle, index)
            val groupPtr = FFmpegNative.streamGroupEntryGroup(handle, index)
            AvStreamGroupEntry(
                type = entryType,
                streamIndex = if (streamPtr != 0L) FFmpegNative.streamIndex(streamPtr) else -1,
                groupIndex = if (groupPtr != 0L) {
                    FFmpegNative.streamGroupGetInt(groupPtr, AvStreamGroupField.INDEX)
                } else {
                    -1
                },
            )
        }

    public fun addStream(stream: AvStream) {
        AvError.check(FFmpegNative.streamGroupAddStream(handle, stream.handle), "avformat_stream_group_add_stream")
    }

    public fun addStreamGroup(group: AvStreamGroup) {
        AvError.check(
            FFmpegNative.streamGroupAddStreamGroup(handle, group.handle),
            "avformat_stream_group_add_stream_group",
        )
    }

    public fun metadata(): Map<String, String> = buildMap {
        for (i in 0 until FFmpegNative.streamGroupMetadataCount(handle)) {
            val key = FFmpegNative.streamGroupMetadataKeyAt(handle, i) ?: continue
            put(key, FFmpegNative.streamGroupMetadataValueAt(handle, i).orEmpty())
        }
    }

    public fun metadata(key: String): String? = FFmpegNative.streamGroupMetadataGet(handle, key)

    public fun setMetadata(key: String, value: String?) {
        AvError.check(
            FFmpegNative.streamGroupMetadataSet(handle, key, value),
            "av_dict_set(stream group)",
        )
    }

    public companion object {
        public fun name(type: Int): String? = FFmpegNative.streamGroupName(type)
    }
}
