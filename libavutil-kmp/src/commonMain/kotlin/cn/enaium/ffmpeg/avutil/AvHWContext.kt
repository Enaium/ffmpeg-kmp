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

/** `AVHWDeviceType` constants and discovery helpers. */
public object AvHWDeviceType {
    public const val NONE: Int = 0
    public const val VDPAU: Int = 1
    public const val CUDA: Int = 2
    public const val VAAPI: Int = 3
    public const val DXVA2: Int = 4
    public const val QSV: Int = 5
    public const val VIDEOTOOLBOX: Int = 6
    public const val D3D11VA: Int = 7
    public const val DRM: Int = 8
    public const val OPENCL: Int = 9
    public const val MEDIACODEC: Int = 10
    public const val VULKAN: Int = 11
    public const val D3D12VA: Int = 12
    public const val AMF: Int = 13
    public const val OHCODEC: Int = 14

    /** `av_hwdevice_find_type_by_name`; returns `null` when unknown. */
    public fun find(name: String): Int? =
        FFmpegNative.hwdeviceFindType(name).takeIf { it != NONE }

    /** `av_hwdevice_get_type_name`. */
    public fun name(type: Int): String? = FFmpegNative.hwdeviceTypeName(type)

    /** `av_hwdevice_iterate_types`, starting with [NONE]. */
    public fun all(): List<Int> {
        val result = mutableListOf<Int>()
        var current = NONE
        while (true) {
            current = FFmpegNative.hwdeviceIterateTypes(current)
            if (current == NONE) break
            result.add(current)
        }
        return result
    }
}

/** Fields of `AVHWFramesContext` exposed by [AvHWFrameContext]. */
public object AvHWFrameContextField {
    public const val FORMAT: Int = 0
    public const val SW_FORMAT: Int = 1
    public const val WIDTH: Int = 2
    public const val HEIGHT: Int = 3
    public const val INITIAL_POOL_SIZE: Int = 4
    public const val DEVICE_TYPE: Int = 5
}

/** `AVHWFrameTransferDirection`. */
public object AvHWFrameTransferDirection {
    public const val FROM: Int = 0
    public const val TO: Int = 1
}

/** `AV_HWFRAME_MAP_*` flags. */
public object AvHWFrameMapFlag {
    public const val READ: Int = 1
    public const val WRITE: Int = 2
    public const val OVERWRITE: Int = 4
    public const val DIRECT: Int = 8
}

/** Fields of `AVHWFramesConstraints` exposed by [AvHWConstraints]. */
public object AvHWConstraintsField {
    public const val MIN_WIDTH: Int = 0
    public const val MIN_HEIGHT: Int = 1
    public const val MAX_WIDTH: Int = 2
    public const val MAX_HEIGHT: Int = 3
}

/** A reference-counted `AVHWDeviceContext` (`AVBufferRef` backed). */
public class AvHWDeviceContext(initialHandle: Long) : AutoCloseable {
    private var rawHandle: Long = initialHandle
    public val handle: Long get() = rawHandle
    public val type: Int get() = FFmpegNative.hwdeviceCtxType(handle)

    public fun init() {
        check(handle != 0L) { "AvHWDeviceContext is closed" }
        AvError.check(FFmpegNative.hwdeviceCtxInit(handle), "av_hwdevice_ctx_init")
    }

    public fun ref(): AvHWDeviceContext {
        check(handle != 0L) { "AvHWDeviceContext is closed" }
        val ref = FFmpegNative.hwdeviceCtxRef(handle)
        if (ref == 0L) throw AvException("av_buffer_ref(hwdevice) failed", FFmpegNative.lastError())
        return AvHWDeviceContext(ref)
    }

    public fun createFramesContext(): AvHWFrameContext {
        check(handle != 0L) { "AvHWDeviceContext is closed" }
        return AvHWFrameContext.alloc(this)
    }

    public fun constraints(): AvHWConstraints? {
        check(handle != 0L) { "AvHWDeviceContext is closed" }
        val constraints = FFmpegNative.hwdeviceConstraints(handle)
        return constraints.takeIf { it != 0L }?.let { AvHWConstraints(it) }
    }

    override fun close() {
        if (rawHandle != 0L) {
            FFmpegNative.hwdeviceCtxUnref(rawHandle)
            rawHandle = 0L
        }
    }

    public companion object {
        /** `av_hwdevice_ctx_alloc` for an explicitly initialized device context. */
        public fun allocate(type: Int): AvHWDeviceContext {
            val handle = FFmpegNative.hwdeviceCtxAlloc(type)
            if (handle == 0L) throw AvException("av_hwdevice_ctx_alloc($type) failed", FFmpegNative.lastError())
            return AvHWDeviceContext(handle)
        }

        /** `av_hwdevice_ctx_create`; opens a device by type and optional name. */
        public fun create(
            type: Int,
            device: String? = null,
            options: AvDictionary? = null,
            flags: Int = 0,
        ): AvHWDeviceContext {
            val handle = FFmpegNative.hwdeviceCtxCreate(type, device, options?.handle ?: 0L, flags)
            if (handle == 0L) {
                throw AvException("av_hwdevice_ctx_create($type) failed", FFmpegNative.lastError())
            }
            return AvHWDeviceContext(handle)
        }

        /** `av_hwdevice_ctx_create_derived` (with optional options). */
        public fun derive(
            type: Int,
            source: AvHWDeviceContext,
            options: AvDictionary? = null,
            flags: Int = 0,
        ): AvHWDeviceContext {
            val handle = if (options == null) {
                FFmpegNative.hwdeviceCtxCreateDerived(type, source.handle, flags)
            } else {
                FFmpegNative.hwdeviceCtxCreateDerivedOpts(type, source.handle, options.handle, flags)
            }
            if (handle == 0L) {
                throw AvException("av_hwdevice_ctx_create_derived($type) failed", FFmpegNative.lastError())
            }
            return AvHWDeviceContext(handle)
        }
    }
}

/** A reference-counted `AVHWFramesContext`. */
public class AvHWFrameContext(initialHandle: Long) : AutoCloseable {
    private var rawHandle: Long = initialHandle
    public val handle: Long get() = rawHandle
    public var format: Int
        get() = FFmpegNative.hwframeCtxGetInt(handle, AvHWFrameContextField.FORMAT)
        set(value) {
            AvError.check(
                FFmpegNative.hwframeCtxSetInt(handle, AvHWFrameContextField.FORMAT, value),
                "AVHWFramesContext.format",
            )
        }
    public var swFormat: Int
        get() = FFmpegNative.hwframeCtxGetInt(handle, AvHWFrameContextField.SW_FORMAT)
        set(value) {
            AvError.check(
                FFmpegNative.hwframeCtxSetInt(handle, AvHWFrameContextField.SW_FORMAT, value),
                "AVHWFramesContext.sw_format",
            )
        }
    public var width: Int
        get() = FFmpegNative.hwframeCtxGetInt(handle, AvHWFrameContextField.WIDTH)
        set(value) {
            AvError.check(
                FFmpegNative.hwframeCtxSetInt(handle, AvHWFrameContextField.WIDTH, value),
                "AVHWFramesContext.width",
            )
        }
    public var height: Int
        get() = FFmpegNative.hwframeCtxGetInt(handle, AvHWFrameContextField.HEIGHT)
        set(value) {
            AvError.check(
                FFmpegNative.hwframeCtxSetInt(handle, AvHWFrameContextField.HEIGHT, value),
                "AVHWFramesContext.height",
            )
        }
    public var initialPoolSize: Int
        get() = FFmpegNative.hwframeCtxGetInt(handle, AvHWFrameContextField.INITIAL_POOL_SIZE)
        set(value) {
            AvError.check(
                FFmpegNative.hwframeCtxSetInt(handle, AvHWFrameContextField.INITIAL_POOL_SIZE, value),
                "AVHWFramesContext.initial_pool_size",
            )
        }
    public val deviceType: Int
        get() = FFmpegNative.hwframeCtxGetInt(handle, AvHWFrameContextField.DEVICE_TYPE)

    public fun init() {
        check(handle != 0L) { "AvHWFrameContext is closed" }
        AvError.check(FFmpegNative.hwframeCtxInit(handle), "av_hwframe_ctx_init")
    }

    public fun getBuffer(frame: AvFrame, flags: Int = 0) {
        check(handle != 0L) { "AvHWFrameContext is closed" }
        AvError.check(FFmpegNative.hwframeGetBuffer(handle, frame.handle, flags), "av_hwframe_get_buffer")
    }

    public fun getTransferBuffer(frame: AvFrame) {
        check(handle != 0L) { "AvHWFrameContext is closed" }
        AvError.check(
            FFmpegNative.hwframeGetTransferBuffer(handle, frame.handle),
            "av_hwframe_get_transfer_buffer",
        )
    }

    public fun transferFormats(direction: Int): List<Int> {
        check(handle != 0L) { "AvHWFrameContext is closed" }
        val count = FFmpegNative.hwframeTransferFormatCount(handle, direction)
        if (count <= 0) return emptyList()
        return (0 until count).map { FFmpegNative.hwframeTransferFormatAt(handle, direction, it) }
            .filter { it >= 0 }
    }

    override fun close() {
        if (rawHandle != 0L) {
            FFmpegNative.hwframeCtxUnref(rawHandle)
            rawHandle = 0L
        }
    }

    public companion object {
        public fun alloc(device: AvHWDeviceContext): AvHWFrameContext {
            val handle = FFmpegNative.hwframeCtxAlloc(device.handle)
            if (handle == 0L) {
                throw AvException("av_hwframe_ctx_alloc failed", FFmpegNative.lastError())
            }
            return AvHWFrameContext(handle)
        }

        public fun transferData(dst: AvFrame, src: AvFrame, flags: Int = 0) {
            AvError.check(
                FFmpegNative.hwframeTransferData(dst.handle, src.handle, flags),
                "av_hwframe_transfer_data",
            )
        }

        public fun map(dst: AvFrame, src: AvFrame, flags: Int) {
            AvError.check(
                FFmpegNative.hwframeMap(dst.handle, src.handle, flags),
                "av_hwframe_map",
            )
        }

        public fun createDerived(
            format: Int,
            derivedDevice: AvHWDeviceContext,
            sourceFrames: AvHWFrameContext,
            flags: Int = 0,
        ): AvHWFrameContext {
            val handle = FFmpegNative.hwframeCtxCreateDerived(
                format,
                derivedDevice.handle,
                sourceFrames.handle,
                flags,
            )
            if (handle == 0L) {
                throw AvException(
                    "av_hwframe_ctx_create_derived failed",
                    FFmpegNative.lastError(),
                )
            }
            return AvHWFrameContext(handle)
        }
    }
}

/** `AVHWFramesConstraints` returned by [AvHWDeviceContext.constraints]. */
public class AvHWConstraints internal constructor(private var handle: Long) : AutoCloseable {
    public fun minWidth(): Int = FFmpegNative.hwdeviceConstraintsGetInt(handle, AvHWConstraintsField.MIN_WIDTH)
    public fun minHeight(): Int = FFmpegNative.hwdeviceConstraintsGetInt(handle, AvHWConstraintsField.MIN_HEIGHT)
    public fun maxWidth(): Int = FFmpegNative.hwdeviceConstraintsGetInt(handle, AvHWConstraintsField.MAX_WIDTH)
    public fun maxHeight(): Int = FFmpegNative.hwdeviceConstraintsGetInt(handle, AvHWConstraintsField.MAX_HEIGHT)

    public val validHardwareFormats: List<Int>
        get() = formats(0)
    public val validSoftwareFormats: List<Int>
        get() = formats(1)

    private fun formats(which: Int): List<Int> {
        val count = FFmpegNative.hwdeviceConstraintsFormatCount(handle, which)
        return (0 until count).mapNotNull { index ->
            FFmpegNative.hwdeviceConstraintsFormatAt(handle, which, index).takeIf { it >= 0 }
        }
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.hwdeviceConstraintsFree(handle)
            handle = 0L
        }
    }
}
