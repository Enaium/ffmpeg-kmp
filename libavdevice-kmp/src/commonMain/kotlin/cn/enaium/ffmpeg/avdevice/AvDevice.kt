/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avdevice

import cn.enaium.ffmpeg.avformat.AvFormat
import cn.enaium.ffmpeg.avformat.AvFormatContext
import cn.enaium.ffmpeg.avformat.AvInputFormat
import cn.enaium.ffmpeg.avformat.AvOutputFormat
import cn.enaium.ffmpeg.avutil.AvDictionary
import cn.enaium.ffmpeg.avutil.AvError
import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.avutil.AvVersion
import cn.enaium.ffmpeg.native.FFmpegNative

/** One device returned by [AvDevice.listInputSources] / [AvDevice.listOutputSinks]. */
public data class AvDeviceInfo(
    public val deviceName: String,
    public val deviceDescription: String,
    public val mediaTypes: List<Int>,
)

/**
 * libavdevice registration and device lookup.
 *
 * `avdevice_register_all()` is required before `AvFormat.findInputFormat`
 * can return device formats such as `avfoundation`, `dshow` or `lavfi`.
 */
public object AvDevice {
    public val version: Int get() = FFmpegNative.avdeviceVersion()
    public val versionString: String get() = AvVersion.toString(version)
    public val configuration: String? get() = FFmpegNative.deviceConfiguration()
    public val license: String? get() = FFmpegNative.deviceLicense()

    public fun registerAll() {
        FFmpegNative.deviceRegisterAll()
    }

    /** Registers every device and resolves an input format by short name. */
    public fun findInputFormat(name: String): AvInputFormat? {
        registerAll()
        return AvFormat.findInputFormat(name)
    }

    public fun findOutputFormat(name: String): AvOutputFormat? {
        registerAll()
        return AvFormat.findOutputFormat(name)
    }

    /** Lists input sources for an input device format and/or device name. */
    public fun listInputSources(
        formatName: String? = null,
        deviceName: String? = null,
        options: AvDictionary? = null,
    ): List<AvDeviceInfo> {
        registerAll()
        val format = formatName?.let {
            FFmpegNative.formatFindInputFormat(it).also { handle ->
                if (handle == 0L) throw AvException("input device format '$it' not found")
            }
        } ?: 0L
        val list = FFmpegNative.deviceListInputSources(format, deviceName, options?.handle ?: 0L)
        if (list == 0L) throw AvException("avdevice_list_input_sources failed", FFmpegNative.lastError())
        return readList(list)
    }

    /** Lists output sinks for an output device format and/or device name. */
    public fun listOutputSinks(
        formatName: String? = null,
        deviceName: String? = null,
        options: AvDictionary? = null,
    ): List<AvDeviceInfo> {
        registerAll()
        val format = formatName?.let {
            FFmpegNative.formatFindOutputFormat(it).also { handle ->
                if (handle == 0L) throw AvException("output device format '$it' not found")
            }
        } ?: 0L
        val list = FFmpegNative.deviceListOutputSinks(format, deviceName, options?.handle ?: 0L)
        if (list == 0L) throw AvException("avdevice_list_output_sinks failed", FFmpegNative.lastError())
        return readList(list)
    }

    /** Lists devices from an already opened device [formatContext]. */
    public fun listDevices(formatContext: AvFormatContext): List<AvDeviceInfo> {
        val list = FFmpegNative.deviceListDevices(formatContext.handle)
        if (list == 0L) throw AvException("avdevice_list_devices failed", FFmpegNative.lastError())
        return readList(list)
    }

    public fun sendAppToDevMessage(
        context: AvFormatContext,
        type: Int,
        data: ByteArray = ByteArray(0),
    ) {
        AvError.check(
            FFmpegNative.deviceAppToDevControlMessage(context.handle, type, data),
            "avdevice_app_to_dev_control_message",
        )
    }

    public fun sendDevToAppMessage(
        context: AvFormatContext,
        type: Int,
        data: ByteArray = ByteArray(0),
    ) {
        AvError.check(
            FFmpegNative.deviceDevToAppControlMessage(context.handle, type, data),
            "avdevice_dev_to_app_control_message",
        )
    }

    private fun readList(handle: Long): List<AvDeviceInfo> {
        try {
            val count = FFmpegNative.deviceListCount(handle)
            return (0 until count).map { index ->
                val mediaCount = FFmpegNative.deviceListMediaTypeCount(handle, index)
                AvDeviceInfo(
                    deviceName = FFmpegNative.deviceListName(handle, index).orEmpty(),
                    deviceDescription = FFmpegNative.deviceListDescription(handle, index).orEmpty(),
                    mediaTypes = (0 until mediaCount).mapNotNull { mediaIndex ->
                        val value = FFmpegNative.deviceListMediaTypeAt(handle, index, mediaIndex)
                        if (value < 0) null else value
                    },
                )
            }
        } finally {
            FFmpegNative.deviceListFree(handle)
        }
    }
}
