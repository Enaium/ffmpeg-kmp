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
 * JNI declarations for the C shim. Not for application use: the public
 * modules go through [FFmpegNative], which checks error codes and wraps
 * handles in typed classes. Method names match `jni/ffmpeg_jni.c`.
 */
internal object FFmpegJni {
    external fun versionInfo(): String
    external fun configuration(): String
    external fun license(): String
    external fun lastError(): Int

    external fun avutilVersion(): Int
    external fun avcodecVersion(): Int
    external fun avformatVersion(): Int
    external fun avfilterVersion(): Int
    external fun swscaleVersion(): Int
    external fun swresampleVersion(): Int
    external fun avdeviceVersion(): Int

    external fun logLevel(): Int
    external fun setLogLevel(level: Int)
    external fun logMessage(level: Int, message: String)

    external fun errorEagain(): Int
    external fun errorEof(): Int
    external fun errorEio(): Int
    external fun errorString(error: Int): String

    external fun pixFmtName(format: Int): String?
    external fun pixFmtGet(name: String): Int
    external fun sampleFmtName(format: Int): String?
    external fun sampleFmtGet(name: String): Int
    external fun sampleFmtBytes(format: Int): Int

    external fun dictCreate(): Long
    external fun dictFree(dict: Long)
    external fun dictSet(dict: Long, key: String, value: String): Int
    external fun dictSetInt(dict: Long, key: String, value: Long): Int
    external fun dictGet(dict: Long, key: String): String?
    external fun dictGetInt(dict: Long, key: String, fallback: Long): Long
    external fun dictCount(dict: Long): Int

    external fun frameAlloc(): Long
    external fun frameFree(frame: Long)
    external fun frameUnref(frame: Long)
    external fun frameRef(dst: Long, src: Long): Int
    external fun frameGetBuffer(frame: Long, align: Int): Int
    external fun frameMakeWritable(frame: Long): Int

    external fun frameSetVideo(frame: Long, width: Int, height: Int, format: Int): Int
    external fun frameSetAudio(
        frame: Long,
        sampleRate: Int,
        format: Int,
        nbSamples: Int,
        channels: Int,
    ): Int

    external fun frameWidth(frame: Long): Int
    external fun frameHeight(frame: Long): Int
    external fun frameFormat(frame: Long): Int
    external fun framePts(frame: Long): Long
    external fun setFramePts(frame: Long, pts: Long)
    external fun framePktDts(frame: Long): Long
    external fun frameDuration(frame: Long): Long
    external fun frameNbSamples(frame: Long): Int
    external fun frameSampleRate(frame: Long): Int
    external fun frameChannels(frame: Long): Int
    external fun frameIsKey(frame: Long): Boolean

    external fun frameSampleAspectRatioNum(frame: Long): Int
    external fun frameSampleAspectRatioDen(frame: Long): Int
    external fun setFrameSampleAspectRatio(frame: Long, num: Int, den: Int)
    external fun frameLinesize(frame: Long, plane: Int): Int
    external fun framePlaneSize(frame: Long, plane: Int): Int
    external fun frameCopyPlane(frame: Long, plane: Int, out: ByteArray): Int
    external fun frameWritePlane(frame: Long, plane: Int, data: ByteArray): Int

    external fun bufferAlloc(size: Int): Long
    external fun bufferAllocZ(size: Int): Long
    external fun bufferRef(ref: Long): Long
    external fun bufferUnref(ref: Long)
    external fun bufferIsWritable(ref: Long): Boolean
    external fun bufferMakeWritable(ref: Long): Long
    external fun bufferSize(ref: Long): Int
    external fun bufferCopyData(ref: Long, out: ByteArray): Int
    external fun bufferWriteData(ref: Long, data: ByteArray): Int

    external fun channelLayoutCreate(): Long
    external fun channelLayoutFree(layout: Long)
    external fun channelLayoutDefault(layout: Long, channels: Int): Int
    external fun channelLayoutFromString(layout: Long, value: String): Int
    external fun channelLayoutCopy(dst: Long, src: Long): Int
    external fun channelLayoutClone(src: Long): Long
    external fun channelLayoutCompare(a: Long, b: Long): Int
    external fun channelLayoutChannels(layout: Long): Int
    external fun channelLayoutIsValid(layout: Long): Boolean
    external fun channelLayoutDescribe(layout: Long): String?
    external fun channelLayoutChannelAt(layout: Long, index: Int): Int
    external fun channelLayoutIndexOf(layout: Long, channel: Int): Int

    external fun imageBufferSize(format: Int, width: Int, height: Int, align: Int): Int
    external fun imageCheckSize(width: Int, height: Int): Int
    external fun imageLinesize(format: Int, width: Int, plane: Int): Int
    external fun imageBitsPerPixel(format: Int): Int
    external fun samplesBufferSize(channels: Int, nbSamples: Int, format: Int, align: Int): Int
    external fun sampleFmtIsPlanar(format: Int): Boolean
    external fun getPackedSampleFmt(format: Int): Int
    external fun getPlanarSampleFmt(format: Int): Int

    external fun optSet(obj: Long, name: String, value: String): Int
    external fun optGet(obj: Long, name: String): String?
    external fun optSetInt(obj: Long, name: String, value: Long): Int
    external fun optGetInt(obj: Long, name: String, fallback: Long): Long
    external fun optSetDouble(obj: Long, name: String, value: Double): Int
    external fun optGetDouble(obj: Long, name: String, fallback: Double): Double
    external fun optSetDefaults(obj: Long)
    external fun optFree(obj: Long)

    external fun avctxGetInt(ctx: Long, field: Int): Int
    external fun avctxSetInt(ctx: Long, field: Int, value: Int): Int
    external fun avctxGetInt64(ctx: Long, field: Int): Long
    external fun avctxSetInt64(ctx: Long, field: Int, value: Long): Int
    external fun avctxGetRational(ctx: Long, field: Int): Long
    external fun avctxSetRational(ctx: Long, field: Int, num: Int, den: Int): Int
    external fun avctxSetExtradata(ctx: Long, data: ByteArray): Int
    external fun avctxExtradataSize(ctx: Long): Int
    external fun avctxCopyExtradata(ctx: Long, out: ByteArray): Int

    external fun findDecoderByName(name: String): Long
    external fun findEncoderByName(name: String): Long
    external fun findDecoder(id: Int): Long
    external fun findEncoder(id: Int): Long
    external fun codecName(codec: Long): String?
    external fun codecId(codec: Long): Int
    external fun codecType(codec: Long): Int
    external fun codecIsDecoder(codec: Long): Boolean
    external fun codecIsEncoder(codec: Long): Boolean
    external fun codecIdFromName(name: String): Int

    external fun avctxAlloc(codec: Long): Long
    external fun avctxFree(ctx: Long)
    external fun avctxOpen2(ctx: Long, codec: Long, dict: Long): Int
    external fun avctxSendPacket(ctx: Long, packet: Long): Int
    external fun avctxReceiveFrame(ctx: Long, frame: Long): Int
    external fun avctxSendFrame(ctx: Long, frame: Long): Int
    external fun avctxReceivePacket(ctx: Long, packet: Long): Int
    external fun avctxFlush(ctx: Long)

    external fun packetAlloc(): Long
    external fun packetFree(packet: Long)
    external fun packetUnref(packet: Long)
    external fun packetAllocData(packet: Long, size: Int): Int
    external fun packetSetData(packet: Long, data: ByteArray): Int
    external fun packetSize(packet: Long): Int
    external fun packetCopyData(packet: Long, out: ByteArray): Int
    external fun packetGetInt64(packet: Long, field: Int): Long
    external fun packetSetInt64(packet: Long, field: Int, value: Long)
    external fun packetRescaleTs(
        packet: Long,
        srcNum: Int,
        srcDen: Int,
        dstNum: Int,
        dstDen: Int,
    )
    external fun packetRef(dst: Long, src: Long): Int
    external fun packetCopyProps(dst: Long, src: Long): Int
    external fun packetMoveRef(dst: Long, src: Long)
    external fun packetClone(src: Long): Long
    external fun packetMakeRefcounted(packet: Long): Int
    external fun packetMakeWritable(packet: Long): Int
    external fun packetSetSideData(packet: Long, type: Int, data: ByteArray): Int
    external fun packetGetSideDataSize(packet: Long, type: Int): Int
    external fun packetCopySideData(packet: Long, type: Int, out: ByteArray): Int
    external fun packetRemoveSideData(packet: Long, type: Int): Int
    external fun packetSideDataName(type: Int): String?
    external fun packetGetPos(packet: Long): Long
    external fun packetSetPos(packet: Long, pos: Long)

    external fun bsfFindByName(name: String): Long
    external fun bsfGetName(filter: Long): String?
    external fun bsfAlloc(filter: Long): Long
    external fun bsfFree(ctx: Long)
    external fun bsfInit(ctx: Long): Int
    external fun bsfSendPacket(ctx: Long, packet: Long): Int
    external fun bsfReceivePacket(ctx: Long, packet: Long): Int
    external fun bsfFlush(ctx: Long)
    external fun bsfSetCodecParameters(ctx: Long, par: Long): Int
    external fun bsfGetCodecParameters(ctx: Long, output: Boolean): Long

    external fun parserInit(codecId: Int): Long
    external fun parserClose(parser: Long)
    external fun parserParse(
        parser: Long,
        avctx: Long,
        data: ByteArray,
        out: ByteArray,
        consumed: IntArray,
    ): Int

    external fun codecparAlloc(): Long
    external fun codecparFree(par: Long)
    external fun codecparFromContext(par: Long, ctx: Long): Int
    external fun codecparToContext(ctx: Long, par: Long): Int
    external fun codecparCopy(dst: Long, src: Long): Int
    external fun codecparGetInt(par: Long, field: Int): Int
    external fun codecparSetInt(par: Long, field: Int, value: Int): Int
    external fun codecparGetInt64(par: Long, field: Int): Long
    external fun codecparSetInt64(par: Long, field: Int, value: Long): Int
    external fun codecparGetRational(par: Long, field: Int): Long
    external fun codecparSetRational(par: Long, field: Int, num: Int, den: Int): Int
    external fun codecparSetExtradata(par: Long, data: ByteArray): Int
    external fun codecparExtradataSize(par: Long): Int
    external fun codecparCopyExtradata(par: Long, out: ByteArray): Int

    external fun formatFindInputFormat(name: String): Long
    external fun formatFindOutputFormat(name: String): Long
    external fun inputFormatName(format: Long): String?
    external fun outputFormatName(format: Long): String?

    external fun inputOpen(url: String, dict: Long): Long
    external fun inputOpenFormat(url: String, formatName: String, dict: Long): Long
    external fun inputOpenAvio(avio: Long, formatName: String?, dict: Long): Long
    external fun inputFindStreamInfo(ctx: Long, dict: Long): Int
    external fun inputClose(ctx: Long)
    external fun inputReadFrame(ctx: Long, packet: Long): Int
    external fun inputSeek(ctx: Long, streamIndex: Int, timestamp: Long, flags: Int): Int

    external fun formatNbStreams(ctx: Long): Int
    external fun formatGetStream(ctx: Long, index: Int): Long
    external fun formatStartTime(ctx: Long): Long
    external fun formatDuration(ctx: Long): Long
    external fun formatName(ctx: Long): String?

    external fun outputOpen(formatName: String, filename: String): Long
    external fun outputOpenAvio(formatName: String, avio: Long): Long
    external fun outputWriteHeader(ctx: Long, dict: Long): Int
    external fun outputWritePacket(ctx: Long, packet: Long): Int
    external fun outputWriteTrailer(ctx: Long): Int
    external fun outputClose(ctx: Long)

    external fun formatNewStream(ctx: Long, codec: Long): Long
    external fun streamIndex(stream: Long): Int
    external fun streamTimeBase(stream: Long): Long
    external fun streamSetTimeBase(stream: Long, num: Int, den: Int): Int
    external fun streamDuration(stream: Long): Long
    external fun streamAvgFrameRate(stream: Long): Long
    external fun streamCodecpar(stream: Long): Long
    external fun streamSetCodecpar(stream: Long, par: Long): Int
    external fun avioAlloc(
        bufferSize: Int,
        writeFlag: Boolean,
        read: AvioReadHandler?,
        write: AvioWriteHandler?,
        seek: AvioSeekHandler?,
    ): Long
    external fun avioFree(avio: Long)
    external fun avioFlush(avio: Long)
    external fun avioOpen(url: String, flags: Int, dict: Long): Long
    external fun avioClose(avio: Long)
    external fun avioRead(avio: Long, out: ByteArray): Int
    external fun avioWrite(avio: Long, data: ByteArray): Int
    external fun avioSeek(avio: Long, offset: Long, whence: Int): Long
    external fun avioTell(avio: Long): Long
    external fun avioSize(avio: Long): Long
    external fun avioFeof(avio: Long): Boolean
    external fun avioError(avio: Long): Int
    external fun avioOpenDynBuf(): Long
    external fun avioCloseDynBuf(avio: Long): Long
    external fun avioDynBufSize(buf: Long): Int
    external fun avioDynBufCopy(buf: Long, out: ByteArray): Int
    external fun avioDynBufFree(buf: Long)

    external fun formatNetworkInit(): Int
    external fun formatNetworkDeinit()
    external fun formatSeekFile(
        ctx: Long,
        streamIndex: Int,
        minTs: Long,
        ts: Long,
        maxTs: Long,
        flags: Int,
    ): Int
    external fun outputWriteFrame(ctx: Long, packet: Long): Int
    external fun formatFindBestStream(ctx: Long, type: Int, wanted: Int, related: Int): Int
    external fun formatFlush(ctx: Long): Int
    external fun formatMetadataCount(ctx: Long): Int
    external fun formatMetadataKeyAt(ctx: Long, index: Int): String?
    external fun formatMetadataValueAt(ctx: Long, index: Int): String?
    external fun formatMetadataGet(ctx: Long, key: String): String?
    external fun formatMetadataSet(ctx: Long, key: String, value: String?): Int
    external fun streamMetadataCount(stream: Long): Int
    external fun streamMetadataKeyAt(stream: Long, index: Int): String?
    external fun streamMetadataValueAt(stream: Long, index: Int): String?
    external fun streamMetadataGet(stream: Long, key: String): String?
    external fun streamMetadataSet(stream: Long, key: String, value: String?): Int

    external fun filterFindByName(name: String): Long
    external fun filterName(filter: Long): String?
    external fun filterDescription(filter: Long): String?
    external fun filterCount(): Int
    external fun filterNameAt(index: Int): String?
    external fun filterDescriptionAt(index: Int): String?

    external fun graphAlloc(): Long
    external fun graphFree(graph: Long)
    external fun graphCreateFilter(
        graph: Long,
        name: String,
        instanceName: String,
        args: String?,
    ): Long
    external fun graphLink(src: Long, srcPad: Int, dst: Long, dstPad: Int): Int
    external fun graphConfig(graph: Long): Int
    external fun graphParse(graph: Long, filters: String): Int
    external fun graphGetFilter(graph: Long, name: String): Long
    external fun graphDump(graph: Long): String?
    external fun graphSegmentParse(graph: Long, filters: String): Long
    external fun graphSegmentCreateFilters(segment: Long): Int
    external fun graphSegmentApplyOpts(segment: Long): Int
    external fun graphSegmentInit(segment: Long): Int
    external fun graphSegmentLink(segment: Long): Int
    external fun graphSegmentApply(segment: Long): Int
    external fun graphSegmentFree(segment: Long)
    external fun buffersrcAddFrame(src: Long, frame: Long): Int
    external fun buffersrcAddFrameFlags(src: Long, frame: Long, flags: Int): Int
    external fun buffersinkGetFrame(sink: Long, frame: Long): Int
    external fun buffersinkGetFrameFlags(sink: Long, frame: Long, flags: Int): Int
    external fun buffersinkGetSamples(sink: Long, frame: Long, nbSamples: Int): Int
    external fun buffersinkMediaType(sink: Long): Int
    external fun buffersinkFormat(sink: Long): Int
    external fun buffersinkTimeBase(sink: Long): Long
    external fun buffersinkFrameRate(sink: Long): Long
    external fun buffersinkWidth(sink: Long): Int
    external fun buffersinkHeight(sink: Long): Int
    external fun buffersinkSampleRate(sink: Long): Int
    external fun buffersinkChannels(sink: Long): Int
    external fun buffersinkSampleAspectRatio(sink: Long): Long
    external fun buffersinkGetChLayout(sink: Long): Long

    external fun swsGetContext(
        srcWidth: Int,
        srcHeight: Int,
        srcFormat: Int,
        dstWidth: Int,
        dstHeight: Int,
        dstFormat: Int,
        flags: Int,
    ): Long
    external fun swsFreeContext(ctx: Long)
    external fun swsScaleFrame(ctx: Long, dst: Long, src: Long): Int
    external fun swsScaleRaw(ctx: Long, dst: Long, src: Long): Int
    external fun swsFrameStart(ctx: Long, dst: Long, src: Long): Int
    external fun swsFrameSetup(ctx: Long, dst: Long, src: Long): Int
    external fun swsFrameEnd(ctx: Long)
    external fun swsSendSlice(ctx: Long, start: Int, height: Int): Int
    external fun swsReceiveSlice(ctx: Long, start: Int, height: Int): Int
    external fun swsReceiveSliceAlignment(ctx: Long): Int
    external fun swsIsSupportedInput(format: Int): Int
    external fun swsIsSupportedOutput(format: Int): Int
    external fun swsIsSupportedEndianness(format: Int): Int
    external fun swsTestFormat(format: Int, output: Int): Int
    external fun swsTestColorspace(colorspace: Int, output: Int): Int
    external fun swsTestPrimaries(primaries: Int, output: Int): Int
    external fun swsTestTransfer(transfer: Int, output: Int): Int
    external fun swsTestFrame(frame: Long, output: Int): Int
    external fun swsGetColorspace(ctx: Long, out: ByteArray): Int
    external fun swsSetColorspace(
        ctx: Long,
        srcRange: Int,
        dstRange: Int,
        brightness: Int,
        contrast: Int,
        saturation: Int,
    ): Int

    external fun swrAllocSetOpts(
        outSampleRate: Int,
        outFormat: Int,
        outChannels: Int,
        inSampleRate: Int,
        inFormat: Int,
        inChannels: Int,
    ): Long
    external fun swrAllocSetOpts2(
        outLayout: Long,
        outFormat: Int,
        outSampleRate: Int,
        inLayout: Long,
        inFormat: Int,
        inSampleRate: Int,
    ): Long
    external fun swrInit(ctx: Long): Int
    external fun swrIsInitialized(ctx: Long): Boolean
    external fun swrClose(ctx: Long)
    external fun swrConvert(ctx: Long, outFrame: Long, outCount: Int, inFrame: Long, inCount: Int): Int
    external fun swrConvertFrame(ctx: Long, out: Long, input: Long): Int
    external fun swrOutSamples(ctx: Long, inSamples: Int): Int
    external fun swrGetDelay(ctx: Long, base: Long): Long
    external fun swrSetCompensation(ctx: Long, sampleDelta: Int, compensationDistance: Int): Int
    external fun swrSetChannelMapping(ctx: Long, map: ByteArray, count: Int): Int
    external fun swrDropOutput(ctx: Long, count: Int): Int
    external fun swrInjectSilence(ctx: Long, count: Int): Int
    external fun swrNextPts(ctx: Long, pts: Long): Long
    external fun swrConfigFrame(ctx: Long, outFrame: Long, inFrame: Long): Int
    external fun swrFree(ctx: Long)

    external fun deviceRegisterAll()
    external fun deviceListInputSources(device: Long, deviceName: String?, dict: Long): Long
    external fun deviceListOutputSinks(device: Long, deviceName: String?, dict: Long): Long
    external fun deviceListDevices(formatCtx: Long): Long
    external fun deviceListFree(list: Long)
    external fun deviceListCount(list: Long): Int
    external fun deviceListDefault(list: Long): Int
    external fun deviceListName(list: Long, index: Int): String?
    external fun deviceListDescription(list: Long, index: Int): String?
    external fun deviceListMediaTypeCount(list: Long, index: Int): Int
    external fun deviceListMediaTypeAt(list: Long, index: Int, mediaIndex: Int): Int
    external fun deviceAppToDevControlMessage(ctx: Long, type: Int, data: ByteArray): Int
    external fun deviceDevToAppControlMessage(ctx: Long, type: Int, data: ByteArray): Int
    external fun deviceConfiguration(): String?
    external fun deviceLicense(): String?
}
