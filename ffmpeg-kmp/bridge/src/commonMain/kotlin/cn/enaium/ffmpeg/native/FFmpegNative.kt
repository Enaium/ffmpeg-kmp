/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.native

/**
 * Low-level bridge to the C shim (`jni/ffmpeg_kmp.c`).
 *
 * The high-level modules (`libavutil-kmp`, `libavcodec-kmp`, ...) own the
 * public API; this object is deliberately untyped: handles are `Long` values
 * (native pointers), strings are copied across the boundary, and every call
 * returns FFmpeg's own error code instead of throwing. JVM implements it with
 * JNI, Kotlin/Native with cinterop.
 *
 * A handle of `0` is the null pointer. Callers must close every handle they
 * create; the high-level classes do that in `close()`.
 */
public expect object FFmpegNative {
    // ==================== Versions and build information ====================

    public fun versionInfo(): String
    public fun configuration(): String
    public fun license(): String

    /** Error code of the last call that can fail without returning one. */
    public fun lastError(): Int

    public fun avutilVersion(): Int
    public fun avcodecVersion(): Int
    public fun avformatVersion(): Int
    public fun avfilterVersion(): Int
    public fun swscaleVersion(): Int
    public fun swresampleVersion(): Int
    public fun avdeviceVersion(): Int

    // ==================== libavutil ====================

    public fun logLevel(): Int
    public fun setLogLevel(level: Int)
    public fun logMessage(level: Int, message: String)

    public fun errorEagain(): Int
    public fun errorEof(): Int
    public fun errorEio(): Int
    public fun errorString(error: Int): String

    public fun pixFmtName(format: Int): String?
    public fun pixFmtGet(name: String): Int
    public fun sampleFmtName(format: Int): String?
    public fun sampleFmtGet(name: String): Int
    public fun sampleFmtBytes(format: Int): Int

    public fun dictCreate(): Long
    public fun dictFree(dict: Long)
    public fun dictSet(dict: Long, key: String, value: String): Int
    public fun dictSetInt(dict: Long, key: String, value: Long): Int
    public fun dictGet(dict: Long, key: String): String?
    public fun dictGetInt(dict: Long, key: String, fallback: Long): Long
    public fun dictCount(dict: Long): Int

    public fun frameAlloc(): Long
    public fun frameFree(frame: Long)
    public fun frameUnref(frame: Long)
    public fun frameRef(dst: Long, src: Long): Int
    public fun frameGetBuffer(frame: Long, align: Int): Int
    public fun frameMakeWritable(frame: Long): Int

    public fun frameSetVideo(frame: Long, width: Int, height: Int, format: Int): Int
    public fun frameSetAudio(
        frame: Long,
        sampleRate: Int,
        format: Int,
        nbSamples: Int,
        channels: Int,
    ): Int

    public fun frameWidth(frame: Long): Int
    public fun frameHeight(frame: Long): Int
    public fun frameFormat(frame: Long): Int
    public fun framePts(frame: Long): Long
    public fun setFramePts(frame: Long, pts: Long)
    public fun framePktDts(frame: Long): Long
    public fun frameDuration(frame: Long): Long
    public fun frameNbSamples(frame: Long): Int
    public fun frameSampleRate(frame: Long): Int
    public fun frameChannels(frame: Long): Int
    public fun frameIsKey(frame: Long): Boolean

    public fun frameSampleAspectRatioNum(frame: Long): Int
    public fun frameSampleAspectRatioDen(frame: Long): Int
    public fun setFrameSampleAspectRatio(frame: Long, num: Int, den: Int)
    public fun frameLinesize(frame: Long, plane: Int): Int
    public fun framePlaneSize(frame: Long, plane: Int): Int
    public fun frameCopyPlane(frame: Long, plane: Int, out: ByteArray): Int
    public fun frameWritePlane(frame: Long, plane: Int, data: ByteArray): Int

    public fun bufferAlloc(size: Int): Long
    public fun bufferAllocZ(size: Int): Long
    public fun bufferRef(ref: Long): Long
    public fun bufferUnref(ref: Long)
    public fun bufferIsWritable(ref: Long): Boolean
    public fun bufferMakeWritable(ref: Long): Long
    public fun bufferSize(ref: Long): Int
    public fun bufferCopyData(ref: Long, out: ByteArray): Int
    public fun bufferWriteData(ref: Long, data: ByteArray): Int

    public fun channelLayoutCreate(): Long
    public fun channelLayoutFree(layout: Long)
    public fun channelLayoutDefault(layout: Long, channels: Int): Int
    public fun channelLayoutFromString(layout: Long, value: String): Int
    public fun channelLayoutCopy(dst: Long, src: Long): Int
    public fun channelLayoutClone(src: Long): Long
    public fun channelLayoutCompare(a: Long, b: Long): Int
    public fun channelLayoutChannels(layout: Long): Int
    public fun channelLayoutIsValid(layout: Long): Boolean
    public fun channelLayoutDescribe(layout: Long): String?
    public fun channelLayoutChannelAt(layout: Long, index: Int): Int
    public fun channelLayoutIndexOf(layout: Long, channel: Int): Int

    public fun imageBufferSize(format: Int, width: Int, height: Int, align: Int): Int
    public fun imageCheckSize(width: Int, height: Int): Int
    public fun imageLinesize(format: Int, width: Int, plane: Int): Int
    public fun imageBitsPerPixel(format: Int): Int
    public fun samplesBufferSize(channels: Int, nbSamples: Int, format: Int, align: Int): Int
    public fun sampleFmtIsPlanar(format: Int): Boolean
    public fun getPackedSampleFmt(format: Int): Int
    public fun getPlanarSampleFmt(format: Int): Int

    public fun optSet(obj: Long, name: String, value: String): Int
    public fun optGet(obj: Long, name: String): String?
    public fun optSetInt(obj: Long, name: String, value: Long): Int
    public fun optGetInt(obj: Long, name: String, fallback: Long): Long
    public fun optSetDouble(obj: Long, name: String, value: Double): Int
    public fun optGetDouble(obj: Long, name: String, fallback: Double): Double
    public fun optSetDefaults(obj: Long)
    public fun optFree(obj: Long)

    // ==================== libavcodec ====================

    /** [field]: `FK_CODEC_CONTEXT_FIELD_*` from `libavcodec-kmp`. */
    public fun avctxGetInt(ctx: Long, field: Int): Int
    public fun avctxSetInt(ctx: Long, field: Int, value: Int): Int

    /** [field]: `FK_CODEC_CONTEXT_INT64_FIELD_*` from `libavcodec-kmp`. */
    public fun avctxGetInt64(ctx: Long, field: Int): Long
    public fun avctxSetInt64(ctx: Long, field: Int, value: Long): Int

    /**
     * Packs `num` in the high 32 bits and `den` in the low 32 bits.
     * [field]: `FK_CODEC_CONTEXT_RATIONAL_FIELD_*`.
     */
    public fun avctxGetRational(ctx: Long, field: Int): Long
    public fun avctxSetRational(ctx: Long, field: Int, num: Int, den: Int): Int
    public fun avctxSetExtradata(ctx: Long, data: ByteArray): Int
    public fun avctxExtradataSize(ctx: Long): Int
    public fun avctxCopyExtradata(ctx: Long, out: ByteArray): Int
    public fun avctxSetSubtitleHeader(ctx: Long, data: ByteArray): Int
    public fun avctxSubtitleHeaderSize(ctx: Long): Int
    public fun avctxCopySubtitleHeader(ctx: Long, out: ByteArray): Int

    public fun findDecoderByName(name: String): Long
    public fun findEncoderByName(name: String): Long
    public fun findDecoder(id: Int): Long
    public fun findEncoder(id: Int): Long
    public fun codecName(codec: Long): String?
    public fun codecId(codec: Long): Int
    public fun codecType(codec: Long): Int
    public fun codecIsDecoder(codec: Long): Boolean
    public fun codecIsEncoder(codec: Long): Boolean
    public fun codecIdFromName(name: String): Int

    public fun avctxAlloc(codec: Long): Long
    public fun avctxFree(ctx: Long)
    public fun avctxOpen2(ctx: Long, codec: Long, dict: Long): Int
    public fun avctxSendPacket(ctx: Long, packet: Long): Int
    public fun avctxReceiveFrame(ctx: Long, frame: Long): Int
    public fun avctxSendFrame(ctx: Long, frame: Long): Int
    public fun avctxReceivePacket(ctx: Long, packet: Long): Int
    public fun avctxFlush(ctx: Long)

    public fun packetAlloc(): Long
    public fun packetFree(packet: Long)
    public fun packetUnref(packet: Long)
    public fun packetAllocData(packet: Long, size: Int): Int
    public fun packetSetData(packet: Long, data: ByteArray): Int
    public fun packetSize(packet: Long): Int
    public fun packetCopyData(packet: Long, out: ByteArray): Int

    /** [field]: `FK_PACKET_FIELD_*` from `libavcodec-kmp`. */
    public fun packetGetInt64(packet: Long, field: Int): Long
    public fun packetSetInt64(packet: Long, field: Int, value: Long)
    public fun packetRescaleTs(
        packet: Long,
        srcNum: Int,
        srcDen: Int,
        dstNum: Int,
        dstDen: Int,
    )

    public fun packetRef(dst: Long, src: Long): Int
    public fun packetCopyProps(dst: Long, src: Long): Int
    public fun packetMoveRef(dst: Long, src: Long)
    public fun packetClone(src: Long): Long
    public fun packetMakeRefcounted(packet: Long): Int
    public fun packetMakeWritable(packet: Long): Int
    public fun packetSetSideData(packet: Long, type: Int, data: ByteArray): Int
    public fun packetGetSideDataSize(packet: Long, type: Int): Int
    public fun packetCopySideData(packet: Long, type: Int, out: ByteArray): Int
    public fun packetRemoveSideData(packet: Long, type: Int): Int
    public fun packetSideDataName(type: Int): String?
    public fun packetGetPos(packet: Long): Long
    public fun packetSetPos(packet: Long, pos: Long)

    public fun bsfFindByName(name: String): Long
    public fun bsfGetName(filter: Long): String?
    public fun bsfAlloc(filter: Long): Long
    public fun bsfFree(ctx: Long)
    public fun bsfInit(ctx: Long): Int
    public fun bsfSendPacket(ctx: Long, packet: Long): Int
    public fun bsfReceivePacket(ctx: Long, packet: Long): Int
    public fun bsfFlush(ctx: Long)
    public fun bsfSetCodecParameters(ctx: Long, par: Long): Int
    public fun bsfGetCodecParameters(ctx: Long, output: Boolean): Long

    public fun parserInit(codecId: Int): Long
    public fun parserClose(parser: Long)
    public fun parserParse(
        parser: Long,
        avctx: Long,
        data: ByteArray,
        out: ByteArray,
        consumed: IntArray,
    ): Int

    public fun codecparAlloc(): Long
    public fun codecparFree(par: Long)
    public fun codecparFromContext(par: Long, ctx: Long): Int
    public fun codecparToContext(ctx: Long, par: Long): Int
    public fun codecparCopy(dst: Long, src: Long): Int

    /** [field]: `FK_CODEC_PARAMETERS_FIELD_*` from `libavcodec-kmp`. */
    public fun codecparGetInt(par: Long, field: Int): Int
    public fun codecparSetInt(par: Long, field: Int, value: Int): Int

    /** [field]: `FK_CODEC_PARAMETERS_INT64_FIELD_*` from `libavcodec-kmp`. */
    public fun codecparGetInt64(par: Long, field: Int): Long
    public fun codecparSetInt64(par: Long, field: Int, value: Long): Int

    /** Packs `num` in the high 32 bits and `den` in the low 32 bits. */
    public fun codecparGetRational(par: Long, field: Int): Long
    public fun codecparSetRational(par: Long, field: Int, num: Int, den: Int): Int
    public fun codecparSetExtradata(par: Long, data: ByteArray): Int
    public fun codecparExtradataSize(par: Long): Int
    public fun codecparCopyExtradata(par: Long, out: ByteArray): Int

    // ==================== libavformat ====================

    public fun formatFindInputFormat(name: String): Long
    public fun formatFindOutputFormat(name: String): Long
    public fun inputFormatName(format: Long): String?
    public fun outputFormatName(format: Long): String?

    public fun inputOpen(url: String, dict: Long): Long
    public fun inputOpenFormat(url: String, formatName: String, dict: Long): Long
    public fun inputOpenAvio(avio: Long, formatName: String?, dict: Long): Long
    public fun inputFindStreamInfo(ctx: Long, dict: Long): Int
    public fun inputClose(ctx: Long)
    public fun inputReadFrame(ctx: Long, packet: Long): Int
    public fun inputSeek(ctx: Long, streamIndex: Int, timestamp: Long, flags: Int): Int

    public fun formatNbStreams(ctx: Long): Int
    public fun formatGetStream(ctx: Long, index: Int): Long
    public fun formatStartTime(ctx: Long): Long
    public fun formatDuration(ctx: Long): Long
    public fun formatName(ctx: Long): String?

    public fun outputOpen(formatName: String, filename: String): Long
    public fun outputOpenAvio(formatName: String, avio: Long): Long
    public fun outputWriteHeader(ctx: Long, dict: Long): Int
    public fun outputWritePacket(ctx: Long, packet: Long): Int
    public fun outputWriteTrailer(ctx: Long): Int
    public fun outputClose(ctx: Long)

    public fun formatNewStream(ctx: Long, codec: Long): Long
    public fun streamIndex(stream: Long): Int
    public fun streamTimeBase(stream: Long): Long
    public fun streamSetTimeBase(stream: Long, num: Int, den: Int): Int
    public fun streamDuration(stream: Long): Long
    public fun streamAvgFrameRate(stream: Long): Long
    public fun streamCodecpar(stream: Long): Long
    public fun streamSetCodecpar(stream: Long, par: Long): Int

    public fun avioAlloc(
        bufferSize: Int,
        writeFlag: Boolean,
        read: AvioReadHandler?,
        write: AvioWriteHandler?,
        seek: AvioSeekHandler?,
    ): Long
    public fun avioFree(avio: Long)
    public fun avioFlush(avio: Long)
    public fun avioOpen(url: String, flags: Int, dict: Long): Long
    public fun avioClose(avio: Long)
    public fun avioRead(avio: Long, out: ByteArray): Int
    public fun avioWrite(avio: Long, data: ByteArray): Int
    public fun avioSeek(avio: Long, offset: Long, whence: Int): Long
    public fun avioTell(avio: Long): Long
    public fun avioSize(avio: Long): Long
    public fun avioFeof(avio: Long): Boolean
    public fun avioError(avio: Long): Int
    public fun avioOpenDynBuf(): Long
    public fun avioCloseDynBuf(avio: Long): Long
    public fun avioDynBufSize(buf: Long): Int
    public fun avioDynBufCopy(buf: Long, out: ByteArray): Int
    public fun avioDynBufFree(buf: Long)

    public fun formatNetworkInit(): Int
    public fun formatNetworkDeinit()
    public fun formatSeekFile(
        ctx: Long,
        streamIndex: Int,
        minTs: Long,
        ts: Long,
        maxTs: Long,
        flags: Int,
    ): Int
    public fun outputWriteFrame(ctx: Long, packet: Long): Int
    public fun formatFindBestStream(ctx: Long, type: Int, wanted: Int, related: Int): Int
    public fun formatFlush(ctx: Long): Int
    public fun formatMetadataCount(ctx: Long): Int
    public fun formatMetadataKeyAt(ctx: Long, index: Int): String?
    public fun formatMetadataValueAt(ctx: Long, index: Int): String?
    public fun formatMetadataGet(ctx: Long, key: String): String?
    public fun formatMetadataSet(ctx: Long, key: String, value: String?): Int
    public fun streamMetadataCount(stream: Long): Int
    public fun streamMetadataKeyAt(stream: Long, index: Int): String?
    public fun streamMetadataValueAt(stream: Long, index: Int): String?
    public fun streamMetadataGet(stream: Long, key: String): String?
    public fun streamMetadataSet(stream: Long, key: String, value: String?): Int

    // ==================== libavfilter ====================

    public fun filterFindByName(name: String): Long
    public fun filterName(filter: Long): String?
    public fun filterDescription(filter: Long): String?
    public fun filterCount(): Int
    public fun filterNameAt(index: Int): String?
    public fun filterDescriptionAt(index: Int): String?

    public fun graphAlloc(): Long
    public fun graphFree(graph: Long)
    public fun graphCreateFilter(graph: Long, name: String, instanceName: String, args: String?): Long
    public fun graphLink(src: Long, srcPad: Int, dst: Long, dstPad: Int): Int
    public fun graphConfig(graph: Long): Int
    public fun graphParse(graph: Long, filters: String): Int
    public fun graphGetFilter(graph: Long, name: String): Long
    public fun graphDump(graph: Long): String?
    public fun graphSegmentParse(graph: Long, filters: String): Long
    public fun graphSegmentCreateFilters(segment: Long): Int
    public fun graphSegmentApplyOpts(segment: Long): Int
    public fun graphSegmentInit(segment: Long): Int
    public fun graphSegmentLink(segment: Long): Int
    public fun graphSegmentApply(segment: Long): Int
    public fun graphSegmentFree(segment: Long)
    public fun buffersrcAddFrame(src: Long, frame: Long): Int
    public fun buffersrcAddFrameFlags(src: Long, frame: Long, flags: Int): Int
    public fun buffersinkGetFrame(sink: Long, frame: Long): Int
    public fun buffersinkGetFrameFlags(sink: Long, frame: Long, flags: Int): Int
    public fun buffersinkGetSamples(sink: Long, frame: Long, nbSamples: Int): Int
    public fun buffersinkMediaType(sink: Long): Int
    public fun buffersinkFormat(sink: Long): Int
    public fun buffersinkTimeBase(sink: Long): Long
    public fun buffersinkFrameRate(sink: Long): Long
    public fun buffersinkWidth(sink: Long): Int
    public fun buffersinkHeight(sink: Long): Int
    public fun buffersinkSampleRate(sink: Long): Int
    public fun buffersinkChannels(sink: Long): Int
    public fun buffersinkSampleAspectRatio(sink: Long): Long
    public fun buffersinkGetChLayout(sink: Long): Long

    // ==================== libswscale ====================

    public fun swsGetContext(
        srcWidth: Int,
        srcHeight: Int,
        srcFormat: Int,
        dstWidth: Int,
        dstHeight: Int,
        dstFormat: Int,
        flags: Int,
    ): Long

    public fun swsFreeContext(ctx: Long)
    public fun swsScaleFrame(ctx: Long, dst: Long, src: Long): Int
    public fun swsScaleRaw(ctx: Long, dst: Long, src: Long): Int
    public fun swsFrameStart(ctx: Long, dst: Long, src: Long): Int
    public fun swsFrameSetup(ctx: Long, dst: Long, src: Long): Int
    public fun swsFrameEnd(ctx: Long)
    public fun swsSendSlice(ctx: Long, start: Int, height: Int): Int
    public fun swsReceiveSlice(ctx: Long, start: Int, height: Int): Int
    public fun swsReceiveSliceAlignment(ctx: Long): Int
    public fun swsIsSupportedInput(format: Int): Int
    public fun swsIsSupportedOutput(format: Int): Int
    public fun swsIsSupportedEndianness(format: Int): Int
    public fun swsTestFormat(format: Int, output: Int): Int
    public fun swsTestColorspace(colorspace: Int, output: Int): Int
    public fun swsTestPrimaries(primaries: Int, output: Int): Int
    public fun swsTestTransfer(transfer: Int, output: Int): Int
    public fun swsTestFrame(frame: Long, output: Int): Int
    public fun swsGetColorspace(ctx: Long, out: ByteArray): Int
    public fun swsSetColorspace(
        ctx: Long,
        srcRange: Int,
        dstRange: Int,
        brightness: Int,
        contrast: Int,
        saturation: Int,
    ): Int

    // ==================== libswresample ====================

    public fun swrAllocSetOpts(
        outSampleRate: Int,
        outFormat: Int,
        outChannels: Int,
        inSampleRate: Int,
        inFormat: Int,
        inChannels: Int,
    ): Long

    public fun swrInit(ctx: Long): Int
    public fun swrConvertFrame(ctx: Long, out: Long, input: Long): Int
    public fun swrOutSamples(ctx: Long, inSamples: Int): Int
    public fun swrFree(ctx: Long)
    public fun swrAllocSetOpts2(
        outLayout: Long,
        outFormat: Int,
        outSampleRate: Int,
        inLayout: Long,
        inFormat: Int,
        inSampleRate: Int,
    ): Long
    public fun swrIsInitialized(ctx: Long): Boolean
    public fun swrClose(ctx: Long)
    public fun swrConvert(ctx: Long, outFrame: Long, outCount: Int, inFrame: Long, inCount: Int): Int
    public fun swrGetDelay(ctx: Long, base: Long): Long
    public fun swrSetCompensation(ctx: Long, sampleDelta: Int, compensationDistance: Int): Int
    public fun swrSetChannelMapping(ctx: Long, map: ByteArray, count: Int): Int
    public fun swrDropOutput(ctx: Long, count: Int): Int
    public fun swrInjectSilence(ctx: Long, count: Int): Int
    public fun swrNextPts(ctx: Long, pts: Long): Long
    public fun swrConfigFrame(ctx: Long, outFrame: Long, inFrame: Long): Int

    // ==================== libavdevice ====================

    public fun deviceRegisterAll()
    public fun deviceListInputSources(device: Long, deviceName: String?, dict: Long): Long
    public fun deviceListOutputSinks(device: Long, deviceName: String?, dict: Long): Long
    public fun deviceListDevices(formatCtx: Long): Long
    public fun deviceListFree(list: Long)
    public fun deviceListCount(list: Long): Int
    public fun deviceListDefault(list: Long): Int
    public fun deviceListName(list: Long, index: Int): String?
    public fun deviceListDescription(list: Long, index: Int): String?
    public fun deviceListMediaTypeCount(list: Long, index: Int): Int
    public fun deviceListMediaTypeAt(list: Long, index: Int, mediaIndex: Int): Int
    public fun deviceAppToDevControlMessage(ctx: Long, type: Int, data: ByteArray): Int
    public fun deviceDevToAppControlMessage(ctx: Long, type: Int, data: ByteArray): Int
    public fun deviceConfiguration(): String?
    public fun deviceLicense(): String?

    // ==================== P2: libavutil hash, encoding, file ====================

    public fun md5Alloc(): Long
    public fun md5Free(ctx: Long)
    public fun md5Init(ctx: Long)
    public fun md5Update(ctx: Long, data: ByteArray)
    public fun md5Final(ctx: Long, out: ByteArray)

    public fun shaAlloc(): Long
    public fun shaFree(ctx: Long)
    public fun shaInit(ctx: Long, bits: Int): Int
    public fun shaUpdate(ctx: Long, data: ByteArray)
    public fun shaFinal(ctx: Long, out: ByteArray)

    public fun sha512Alloc(): Long
    public fun sha512Free(ctx: Long)
    public fun sha512Init(ctx: Long, bits: Int): Int
    public fun sha512Update(ctx: Long, data: ByteArray)
    public fun sha512Final(ctx: Long, out: ByteArray)

    public fun hmacAlloc(type: Int): Long
    public fun hmacFree(ctx: Long)
    public fun hmacInit(ctx: Long, key: ByteArray)
    public fun hmacUpdate(ctx: Long, data: ByteArray)
    public fun hmacFinal(ctx: Long, out: ByteArray): Int

    public fun crcCalc(id: Int, crc: Int, data: ByteArray): Int
    public fun crcCalcCustom(le: Int, bits: Int, poly: Int, crc: Int, data: ByteArray): Int
    public fun adler32Update(adler: Int, data: ByteArray): Int
    public fun base64Encode(data: ByteArray, out: ByteArray): Int
    public fun base64Decode(value: String, out: ByteArray): Int

    public fun aesAlloc(): Long
    public fun aesFree(ctx: Long)
    public fun aesInit(ctx: Long, key: ByteArray, keyBits: Int, decrypt: Boolean): Int
    public fun aesCrypt(ctx: Long, data: ByteArray, iv: ByteArray?): Int

    public fun fileMap(path: String): Long
    public fun fileMapSize(mapping: Long): Int
    public fun fileMapCopy(mapping: Long, out: ByteArray): Int
    public fun fileMapClose(mapping: Long)

    // ==================== P2: libavutil hardware contexts ====================

    public fun hwdeviceFindType(name: String): Int
    public fun hwdeviceTypeName(type: Int): String?
    public fun hwdeviceIterateTypes(prev: Int): Int
    public fun hwdeviceCtxAlloc(type: Int): Long
    public fun hwdeviceCtxInit(ref: Long): Int
    public fun hwdeviceCtxCreate(type: Int, device: String?, dict: Long, flags: Int): Long
    public fun hwdeviceCtxCreateDerived(type: Int, src: Long, flags: Int): Long
    public fun hwdeviceCtxCreateDerivedOpts(
        type: Int,
        src: Long,
        dict: Long,
        flags: Int,
    ): Long
    public fun hwdeviceCtxRef(ref: Long): Long
    public fun hwdeviceCtxUnref(ref: Long)
    public fun hwdeviceCtxType(ref: Long): Int

    public fun hwframeCtxAlloc(deviceRef: Long): Long
    public fun hwframeCtxInit(ref: Long): Int
    public fun hwframeCtxUnref(ref: Long)
    public fun hwframeCtxGetInt(ref: Long, field: Int): Int
    public fun hwframeCtxSetInt(ref: Long, field: Int, value: Int): Int
    public fun hwframeGetBuffer(ctx: Long, frame: Long, flags: Int): Int
    public fun hwframeGetTransferBuffer(ctx: Long, frame: Long): Int
    public fun hwframeTransferData(dst: Long, src: Long, flags: Int): Int
    public fun hwframeMap(dst: Long, src: Long, flags: Int): Int
    public fun hwframeTransferFormatCount(ctx: Long, direction: Int): Int
    public fun hwframeTransferFormatAt(ctx: Long, direction: Int, index: Int): Int
    public fun hwframeCtxCreateDerived(
        format: Int,
        derivedDevice: Long,
        sourceFrames: Long,
        flags: Int,
    ): Long
    public fun hwdeviceConstraints(ref: Long): Long
    public fun hwdeviceConstraintsGetInt(constraints: Long, field: Int): Int
    public fun hwdeviceConstraintsFormatCount(constraints: Long, which: Int): Int
    public fun hwdeviceConstraintsFormatAt(constraints: Long, which: Int, index: Int): Int
    public fun hwdeviceConstraintsFree(constraints: Long)

    public fun frameSetHwFramesCtx(frame: Long, ref: Long): Int
    public fun frameGetHwFramesCtx(frame: Long): Long
    public fun avctxSetHwDeviceCtx(ctx: Long, ref: Long): Int
    public fun avctxGetHwDeviceCtx(ctx: Long): Long
    public fun avctxSetHwFramesCtx(ctx: Long, ref: Long): Int
    public fun avctxGetHwFramesCtx(ctx: Long): Long

    // ==================== P2: libavcodec subtitles ====================

    public fun subtitleAlloc(): Long
    public fun subtitleFree(subtitle: Long)
    public fun subtitleClear(subtitle: Long)
    public fun subtitleDecode(
        avctx: Long,
        packet: Long,
        subtitle: Long,
        got: IntArray,
    ): Int
    public fun subtitleEncode(avctx: Long, subtitle: Long, out: ByteArray): Int
    public fun subtitleGetInt(subtitle: Long, field: Int): Int
    public fun subtitleSetInt(subtitle: Long, field: Int, value: Int)
    public fun subtitleGetPts(subtitle: Long): Long
    public fun subtitleSetPts(subtitle: Long, pts: Long)
    public fun subtitleRectCount(subtitle: Long): Int
    public fun subtitleRectText(subtitle: Long, index: Int): String?
    public fun subtitleRectAss(subtitle: Long, index: Int): String?
    public fun subtitleRectGetInt(subtitle: Long, index: Int, field: Int): Int
    public fun subtitleRectLinesize(subtitle: Long, index: Int, plane: Int): Int
    public fun subtitleRectCopyData(
        subtitle: Long,
        index: Int,
        plane: Int,
        out: ByteArray,
    ): Int
    public fun subtitleAddRect(
        subtitle: Long,
        type: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ): Int
    public fun subtitleRectSetText(subtitle: Long, index: Int, text: String?): Int
    public fun subtitleRectSetAss(subtitle: Long, index: Int, ass: String?): Int

    // ==================== P2: libavformat programs, chapters, stream groups ====================

    public fun formatNbPrograms(ctx: Long): Int
    public fun formatGetProgram(ctx: Long, index: Int): Long
    public fun formatNbChapters(ctx: Long): Int
    public fun formatGetChapter(ctx: Long, index: Int): Long
    public fun formatNbStreamGroups(ctx: Long): Int
    public fun formatGetStreamGroup(ctx: Long, index: Int): Long
    public fun formatNewProgram(ctx: Long, id: Int): Long
    public fun formatProgramAddStreamIndex(ctx: Long, programId: Int, streamIndex: Int): Int
    public fun formatFindProgramFromStream(ctx: Long, last: Long, streamIndex: Int): Long
    public fun formatProgramCopy(dst: Long, src: Long, programId: Int, flags: Int): Int
    public fun formatStreamGroupCreate(ctx: Long, type: Int, dict: Long): Long
    public fun streamGroupAddStream(group: Long, stream: Long): Int
    public fun streamGroupAddStreamGroup(group: Long, child: Long): Int
    public fun streamGroupName(type: Int): String?
    public fun streamGroupGetInt(group: Long, field: Int): Int
    public fun streamGroupSetInt(group: Long, field: Int, value: Int): Int
    public fun streamGroupGetId(group: Long): Long
    public fun streamGroupSetId(group: Long, value: Long): Int
    public fun streamGroupMetadataCount(group: Long): Int
    public fun streamGroupMetadataKeyAt(group: Long, index: Int): String?
    public fun streamGroupMetadataValueAt(group: Long, index: Int): String?
    public fun streamGroupMetadataGet(group: Long, key: String): String?
    public fun streamGroupMetadataSet(group: Long, key: String, value: String?): Int
    public fun streamGroupEntryType(group: Long, index: Int): Int
    public fun streamGroupEntryStream(group: Long, index: Int): Long
    public fun streamGroupEntryGroup(group: Long, index: Int): Long
    public fun programGetInt(program: Long, field: Int): Int
    public fun programSetInt(program: Long, field: Int, value: Int): Int
    public fun programGetInt64(program: Long, field: Int): Long
    public fun programStreamCount(program: Long): Int
    public fun programStreamIndexAt(program: Long, index: Int): Int
    public fun programMetadataCount(program: Long): Int
    public fun programMetadataKeyAt(program: Long, index: Int): String?
    public fun programMetadataValueAt(program: Long, index: Int): String?
    public fun programMetadataGet(program: Long, key: String): String?
    public fun programMetadataSet(program: Long, key: String, value: String?): Int
    public fun chapterGetId(chapter: Long): Long
    public fun chapterTimeBase(chapter: Long): Long
    public fun chapterGetStart(chapter: Long): Long
    public fun chapterGetEnd(chapter: Long): Long
    public fun chapterMetadataCount(chapter: Long): Int
    public fun chapterMetadataKeyAt(chapter: Long, index: Int): String?
    public fun chapterMetadataValueAt(chapter: Long, index: Int): String?
    public fun chapterMetadataGet(chapter: Long, key: String): String?
    public fun chapterMetadataSet(chapter: Long, key: String, value: String?): Int
}
