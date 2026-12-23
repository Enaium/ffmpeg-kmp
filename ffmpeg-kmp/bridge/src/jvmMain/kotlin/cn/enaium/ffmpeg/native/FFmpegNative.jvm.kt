/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.native

/** JNI implementation of [FFmpegNative]. */
public actual object FFmpegNative {
    init {
        FFmpegJniLoader.load()
    }

    public actual fun versionInfo(): String = FFmpegJni.versionInfo()
    public actual fun configuration(): String = FFmpegJni.configuration()
    public actual fun license(): String = FFmpegJni.license()
    public actual fun lastError(): Int = FFmpegJni.lastError()

    public actual fun avutilVersion(): Int = FFmpegJni.avutilVersion()
    public actual fun avcodecVersion(): Int = FFmpegJni.avcodecVersion()
    public actual fun avformatVersion(): Int = FFmpegJni.avformatVersion()
    public actual fun avfilterVersion(): Int = FFmpegJni.avfilterVersion()
    public actual fun swscaleVersion(): Int = FFmpegJni.swscaleVersion()
    public actual fun swresampleVersion(): Int = FFmpegJni.swresampleVersion()
    public actual fun avdeviceVersion(): Int = FFmpegJni.avdeviceVersion()

    public actual fun logLevel(): Int = FFmpegJni.logLevel()
    public actual fun setLogLevel(level: Int): Unit = FFmpegJni.setLogLevel(level)
    public actual fun logMessage(level: Int, message: String): Unit =
        FFmpegJni.logMessage(level, message)

    public actual fun errorEagain(): Int = FFmpegJni.errorEagain()
    public actual fun errorEof(): Int = FFmpegJni.errorEof()
    public actual fun errorEio(): Int = FFmpegJni.errorEio()
    public actual fun errorString(error: Int): String = FFmpegJni.errorString(error)

    public actual fun pixFmtName(format: Int): String? = FFmpegJni.pixFmtName(format)
    public actual fun pixFmtGet(name: String): Int = FFmpegJni.pixFmtGet(name)
    public actual fun sampleFmtName(format: Int): String? = FFmpegJni.sampleFmtName(format)
    public actual fun sampleFmtGet(name: String): Int = FFmpegJni.sampleFmtGet(name)
    public actual fun sampleFmtBytes(format: Int): Int = FFmpegJni.sampleFmtBytes(format)

    public actual fun dictCreate(): Long = FFmpegJni.dictCreate()
    public actual fun dictFree(dict: Long): Unit = FFmpegJni.dictFree(dict)
    public actual fun dictSet(dict: Long, key: String, value: String): Int =
        FFmpegJni.dictSet(dict, key, value)

    public actual fun dictSetInt(dict: Long, key: String, value: Long): Int =
        FFmpegJni.dictSetInt(dict, key, value)

    public actual fun dictGet(dict: Long, key: String): String? = FFmpegJni.dictGet(dict, key)
    public actual fun dictGetInt(dict: Long, key: String, fallback: Long): Long =
        FFmpegJni.dictGetInt(dict, key, fallback)

    public actual fun dictCount(dict: Long): Int = FFmpegJni.dictCount(dict)

    public actual fun frameAlloc(): Long = FFmpegJni.frameAlloc()
    public actual fun frameFree(frame: Long): Unit = FFmpegJni.frameFree(frame)
    public actual fun frameUnref(frame: Long): Unit = FFmpegJni.frameUnref(frame)
    public actual fun frameRef(dst: Long, src: Long): Int = FFmpegJni.frameRef(dst, src)
    public actual fun frameGetBuffer(frame: Long, align: Int): Int =
        FFmpegJni.frameGetBuffer(frame, align)

    public actual fun frameMakeWritable(frame: Long): Int = FFmpegJni.frameMakeWritable(frame)

    public actual fun frameSetVideo(frame: Long, width: Int, height: Int, format: Int): Int =
        FFmpegJni.frameSetVideo(frame, width, height, format)

    public actual fun frameSetAudio(
        frame: Long,
        sampleRate: Int,
        format: Int,
        nbSamples: Int,
        channels: Int,
    ): Int = FFmpegJni.frameSetAudio(frame, sampleRate, format, nbSamples, channels)

    public actual fun frameWidth(frame: Long): Int = FFmpegJni.frameWidth(frame)
    public actual fun frameHeight(frame: Long): Int = FFmpegJni.frameHeight(frame)
    public actual fun frameFormat(frame: Long): Int = FFmpegJni.frameFormat(frame)
    public actual fun framePts(frame: Long): Long = FFmpegJni.framePts(frame)
    public actual fun setFramePts(frame: Long, pts: Long): Unit = FFmpegJni.setFramePts(frame, pts)
    public actual fun framePktDts(frame: Long): Long = FFmpegJni.framePktDts(frame)
    public actual fun frameDuration(frame: Long): Long = FFmpegJni.frameDuration(frame)
    public actual fun frameNbSamples(frame: Long): Int = FFmpegJni.frameNbSamples(frame)
    public actual fun frameSampleRate(frame: Long): Int = FFmpegJni.frameSampleRate(frame)
    public actual fun frameChannels(frame: Long): Int = FFmpegJni.frameChannels(frame)
    public actual fun frameIsKey(frame: Long): Boolean = FFmpegJni.frameIsKey(frame)

    public actual fun frameSampleAspectRatioNum(frame: Long): Int =
        FFmpegJni.frameSampleAspectRatioNum(frame)

    public actual fun frameSampleAspectRatioDen(frame: Long): Int =
        FFmpegJni.frameSampleAspectRatioDen(frame)

    public actual fun setFrameSampleAspectRatio(frame: Long, num: Int, den: Int): Unit =
        FFmpegJni.setFrameSampleAspectRatio(frame, num, den)

    public actual fun frameLinesize(frame: Long, plane: Int): Int =
        FFmpegJni.frameLinesize(frame, plane)

    public actual fun framePlaneSize(frame: Long, plane: Int): Int =
        FFmpegJni.framePlaneSize(frame, plane)

    public actual fun frameCopyPlane(frame: Long, plane: Int, out: ByteArray): Int =
        FFmpegJni.frameCopyPlane(frame, plane, out)

    public actual fun frameWritePlane(frame: Long, plane: Int, data: ByteArray): Int =
        FFmpegJni.frameWritePlane(frame, plane, data)

    public actual fun bufferAlloc(size: Int): Long = FFmpegJni.bufferAlloc(size)
    public actual fun bufferAllocZ(size: Int): Long = FFmpegJni.bufferAllocZ(size)
    public actual fun bufferRef(ref: Long): Long = FFmpegJni.bufferRef(ref)
    public actual fun bufferUnref(ref: Long): Unit = FFmpegJni.bufferUnref(ref)
    public actual fun bufferIsWritable(ref: Long): Boolean = FFmpegJni.bufferIsWritable(ref)
    public actual fun bufferMakeWritable(ref: Long): Long = FFmpegJni.bufferMakeWritable(ref)
    public actual fun bufferSize(ref: Long): Int = FFmpegJni.bufferSize(ref)
    public actual fun bufferCopyData(ref: Long, out: ByteArray): Int =
        FFmpegJni.bufferCopyData(ref, out)

    public actual fun bufferWriteData(ref: Long, data: ByteArray): Int =
        FFmpegJni.bufferWriteData(ref, data)

    public actual fun channelLayoutCreate(): Long = FFmpegJni.channelLayoutCreate()
    public actual fun channelLayoutFree(layout: Long): Unit = FFmpegJni.channelLayoutFree(layout)
    public actual fun channelLayoutDefault(layout: Long, channels: Int): Int =
        FFmpegJni.channelLayoutDefault(layout, channels)

    public actual fun channelLayoutFromString(layout: Long, value: String): Int =
        FFmpegJni.channelLayoutFromString(layout, value)

    public actual fun channelLayoutCopy(dst: Long, src: Long): Int =
        FFmpegJni.channelLayoutCopy(dst, src)

    public actual fun channelLayoutClone(src: Long): Long = FFmpegJni.channelLayoutClone(src)
    public actual fun channelLayoutCompare(a: Long, b: Long): Int = FFmpegJni.channelLayoutCompare(a, b)
    public actual fun channelLayoutChannels(layout: Long): Int = FFmpegJni.channelLayoutChannels(layout)
    public actual fun channelLayoutIsValid(layout: Long): Boolean =
        FFmpegJni.channelLayoutIsValid(layout)

    public actual fun channelLayoutDescribe(layout: Long): String? =
        FFmpegJni.channelLayoutDescribe(layout)

    public actual fun channelLayoutChannelAt(layout: Long, index: Int): Int =
        FFmpegJni.channelLayoutChannelAt(layout, index)

    public actual fun channelLayoutIndexOf(layout: Long, channel: Int): Int =
        FFmpegJni.channelLayoutIndexOf(layout, channel)

    public actual fun imageBufferSize(format: Int, width: Int, height: Int, align: Int): Int =
        FFmpegJni.imageBufferSize(format, width, height, align)

    public actual fun imageCheckSize(width: Int, height: Int): Int =
        FFmpegJni.imageCheckSize(width, height)

    public actual fun imageLinesize(format: Int, width: Int, plane: Int): Int =
        FFmpegJni.imageLinesize(format, width, plane)

    public actual fun imageBitsPerPixel(format: Int): Int = FFmpegJni.imageBitsPerPixel(format)
    public actual fun samplesBufferSize(channels: Int, nbSamples: Int, format: Int, align: Int): Int =
        FFmpegJni.samplesBufferSize(channels, nbSamples, format, align)

    public actual fun sampleFmtIsPlanar(format: Int): Boolean =
        FFmpegJni.sampleFmtIsPlanar(format)

    public actual fun getPackedSampleFmt(format: Int): Int = FFmpegJni.getPackedSampleFmt(format)
    public actual fun getPlanarSampleFmt(format: Int): Int = FFmpegJni.getPlanarSampleFmt(format)

    public actual fun optSet(obj: Long, name: String, value: String): Int =
        FFmpegJni.optSet(obj, name, value)

    public actual fun optGet(obj: Long, name: String): String? = FFmpegJni.optGet(obj, name)
    public actual fun optSetInt(obj: Long, name: String, value: Long): Int =
        FFmpegJni.optSetInt(obj, name, value)

    public actual fun optGetInt(obj: Long, name: String, fallback: Long): Long =
        FFmpegJni.optGetInt(obj, name, fallback)

    public actual fun optSetDouble(obj: Long, name: String, value: Double): Int =
        FFmpegJni.optSetDouble(obj, name, value)

    public actual fun optGetDouble(obj: Long, name: String, fallback: Double): Double =
        FFmpegJni.optGetDouble(obj, name, fallback)

    public actual fun optSetDefaults(obj: Long): Unit = FFmpegJni.optSetDefaults(obj)
    public actual fun optFree(obj: Long): Unit = FFmpegJni.optFree(obj)

    public actual fun avctxGetInt(ctx: Long, field: Int): Int = FFmpegJni.avctxGetInt(ctx, field)
    public actual fun avctxSetInt(ctx: Long, field: Int, value: Int): Int =
        FFmpegJni.avctxSetInt(ctx, field, value)

    public actual fun avctxGetInt64(ctx: Long, field: Int): Long = FFmpegJni.avctxGetInt64(ctx, field)
    public actual fun avctxSetInt64(ctx: Long, field: Int, value: Long): Int =
        FFmpegJni.avctxSetInt64(ctx, field, value)

    public actual fun avctxGetRational(ctx: Long, field: Int): Long =
        FFmpegJni.avctxGetRational(ctx, field)

    public actual fun avctxSetRational(ctx: Long, field: Int, num: Int, den: Int): Int =
        FFmpegJni.avctxSetRational(ctx, field, num, den)

    public actual fun avctxSetExtradata(ctx: Long, data: ByteArray): Int =
        FFmpegJni.avctxSetExtradata(ctx, data)

    public actual fun avctxExtradataSize(ctx: Long): Int = FFmpegJni.avctxExtradataSize(ctx)
    public actual fun avctxCopyExtradata(ctx: Long, out: ByteArray): Int =
        FFmpegJni.avctxCopyExtradata(ctx, out)

    public actual fun avctxSetSubtitleHeader(ctx: Long, data: ByteArray): Int =
        FFmpegJni.avctxSetSubtitleHeader(ctx, data)

    public actual fun avctxSubtitleHeaderSize(ctx: Long): Int =
        FFmpegJni.avctxSubtitleHeaderSize(ctx)

    public actual fun avctxCopySubtitleHeader(ctx: Long, out: ByteArray): Int =
        FFmpegJni.avctxCopySubtitleHeader(ctx, out)

    public actual fun findDecoderByName(name: String): Long = FFmpegJni.findDecoderByName(name)
    public actual fun findEncoderByName(name: String): Long = FFmpegJni.findEncoderByName(name)
    public actual fun findDecoder(id: Int): Long = FFmpegJni.findDecoder(id)
    public actual fun findEncoder(id: Int): Long = FFmpegJni.findEncoder(id)
    public actual fun codecName(codec: Long): String? = FFmpegJni.codecName(codec)
    public actual fun codecId(codec: Long): Int = FFmpegJni.codecId(codec)
    public actual fun codecType(codec: Long): Int = FFmpegJni.codecType(codec)
    public actual fun codecIsDecoder(codec: Long): Boolean = FFmpegJni.codecIsDecoder(codec)
    public actual fun codecIsEncoder(codec: Long): Boolean = FFmpegJni.codecIsEncoder(codec)
    public actual fun codecIdFromName(name: String): Int = FFmpegJni.codecIdFromName(name)

    public actual fun avctxAlloc(codec: Long): Long = FFmpegJni.avctxAlloc(codec)
    public actual fun avctxFree(ctx: Long): Unit = FFmpegJni.avctxFree(ctx)
    public actual fun avctxOpen2(ctx: Long, codec: Long, dict: Long): Int =
        FFmpegJni.avctxOpen2(ctx, codec, dict)

    public actual fun avctxSendPacket(ctx: Long, packet: Long): Int =
        FFmpegJni.avctxSendPacket(ctx, packet)

    public actual fun avctxReceiveFrame(ctx: Long, frame: Long): Int =
        FFmpegJni.avctxReceiveFrame(ctx, frame)

    public actual fun avctxSendFrame(ctx: Long, frame: Long): Int =
        FFmpegJni.avctxSendFrame(ctx, frame)

    public actual fun avctxReceivePacket(ctx: Long, packet: Long): Int =
        FFmpegJni.avctxReceivePacket(ctx, packet)

    public actual fun avctxFlush(ctx: Long): Unit = FFmpegJni.avctxFlush(ctx)

    public actual fun packetAlloc(): Long = FFmpegJni.packetAlloc()
    public actual fun packetFree(packet: Long): Unit = FFmpegJni.packetFree(packet)
    public actual fun packetUnref(packet: Long): Unit = FFmpegJni.packetUnref(packet)
    public actual fun packetAllocData(packet: Long, size: Int): Int =
        FFmpegJni.packetAllocData(packet, size)

    public actual fun packetSetData(packet: Long, data: ByteArray): Int =
        FFmpegJni.packetSetData(packet, data)

    public actual fun packetSize(packet: Long): Int = FFmpegJni.packetSize(packet)
    public actual fun packetCopyData(packet: Long, out: ByteArray): Int =
        FFmpegJni.packetCopyData(packet, out)

    public actual fun packetGetInt64(packet: Long, field: Int): Long =
        FFmpegJni.packetGetInt64(packet, field)

    public actual fun packetSetInt64(packet: Long, field: Int, value: Long): Unit =
        FFmpegJni.packetSetInt64(packet, field, value)

    public actual fun packetRescaleTs(
        packet: Long,
        srcNum: Int,
        srcDen: Int,
        dstNum: Int,
        dstDen: Int,
    ): Unit = FFmpegJni.packetRescaleTs(packet, srcNum, srcDen, dstNum, dstDen)

    public actual fun packetRef(dst: Long, src: Long): Int = FFmpegJni.packetRef(dst, src)
    public actual fun packetCopyProps(dst: Long, src: Long): Int = FFmpegJni.packetCopyProps(dst, src)
    public actual fun packetMoveRef(dst: Long, src: Long): Unit = FFmpegJni.packetMoveRef(dst, src)
    public actual fun packetClone(src: Long): Long = FFmpegJni.packetClone(src)
    public actual fun packetMakeRefcounted(packet: Long): Int =
        FFmpegJni.packetMakeRefcounted(packet)

    public actual fun packetMakeWritable(packet: Long): Int =
        FFmpegJni.packetMakeWritable(packet)

    public actual fun packetSetSideData(packet: Long, type: Int, data: ByteArray): Int =
        FFmpegJni.packetSetSideData(packet, type, data)

    public actual fun packetGetSideDataSize(packet: Long, type: Int): Int =
        FFmpegJni.packetGetSideDataSize(packet, type)

    public actual fun packetCopySideData(packet: Long, type: Int, out: ByteArray): Int =
        FFmpegJni.packetCopySideData(packet, type, out)

    public actual fun packetRemoveSideData(packet: Long, type: Int): Int =
        FFmpegJni.packetRemoveSideData(packet, type)

    public actual fun packetSideDataName(type: Int): String? = FFmpegJni.packetSideDataName(type)
    public actual fun packetGetPos(packet: Long): Long = FFmpegJni.packetGetPos(packet)
    public actual fun packetSetPos(packet: Long, pos: Long): Unit = FFmpegJni.packetSetPos(packet, pos)

    public actual fun bsfFindByName(name: String): Long = FFmpegJni.bsfFindByName(name)
    public actual fun bsfGetName(filter: Long): String? = FFmpegJni.bsfGetName(filter)
    public actual fun bsfAlloc(filter: Long): Long = FFmpegJni.bsfAlloc(filter)
    public actual fun bsfFree(ctx: Long): Unit = FFmpegJni.bsfFree(ctx)
    public actual fun bsfInit(ctx: Long): Int = FFmpegJni.bsfInit(ctx)
    public actual fun bsfSendPacket(ctx: Long, packet: Long): Int = FFmpegJni.bsfSendPacket(ctx, packet)
    public actual fun bsfReceivePacket(ctx: Long, packet: Long): Int =
        FFmpegJni.bsfReceivePacket(ctx, packet)

    public actual fun bsfFlush(ctx: Long): Unit = FFmpegJni.bsfFlush(ctx)
    public actual fun bsfSetCodecParameters(ctx: Long, par: Long): Int =
        FFmpegJni.bsfSetCodecParameters(ctx, par)

    public actual fun bsfGetCodecParameters(ctx: Long, output: Boolean): Long =
        FFmpegJni.bsfGetCodecParameters(ctx, output)

    public actual fun parserInit(codecId: Int): Long = FFmpegJni.parserInit(codecId)
    public actual fun parserClose(parser: Long): Unit = FFmpegJni.parserClose(parser)
    public actual fun parserParse(
        parser: Long,
        avctx: Long,
        data: ByteArray,
        out: ByteArray,
        consumed: IntArray,
    ): Int = FFmpegJni.parserParse(parser, avctx, data, out, consumed)

    public actual fun codecparAlloc(): Long = FFmpegJni.codecparAlloc()
    public actual fun codecparFree(par: Long): Unit = FFmpegJni.codecparFree(par)
    public actual fun codecparFromContext(par: Long, ctx: Long): Int =
        FFmpegJni.codecparFromContext(par, ctx)

    public actual fun codecparToContext(ctx: Long, par: Long): Int =
        FFmpegJni.codecparToContext(ctx, par)

    public actual fun codecparCopy(dst: Long, src: Long): Int = FFmpegJni.codecparCopy(dst, src)
    public actual fun codecparGetInt(par: Long, field: Int): Int =
        FFmpegJni.codecparGetInt(par, field)

    public actual fun codecparSetInt(par: Long, field: Int, value: Int): Int =
        FFmpegJni.codecparSetInt(par, field, value)

    public actual fun codecparGetInt64(par: Long, field: Int): Long =
        FFmpegJni.codecparGetInt64(par, field)

    public actual fun codecparSetInt64(par: Long, field: Int, value: Long): Int =
        FFmpegJni.codecparSetInt64(par, field, value)

    public actual fun codecparGetRational(par: Long, field: Int): Long =
        FFmpegJni.codecparGetRational(par, field)

    public actual fun codecparSetRational(par: Long, field: Int, num: Int, den: Int): Int =
        FFmpegJni.codecparSetRational(par, field, num, den)

    public actual fun codecparSetExtradata(par: Long, data: ByteArray): Int =
        FFmpegJni.codecparSetExtradata(par, data)

    public actual fun codecparExtradataSize(par: Long): Int = FFmpegJni.codecparExtradataSize(par)
    public actual fun codecparCopyExtradata(par: Long, out: ByteArray): Int =
        FFmpegJni.codecparCopyExtradata(par, out)

    public actual fun formatFindInputFormat(name: String): Long =
        FFmpegJni.formatFindInputFormat(name)

    public actual fun formatFindOutputFormat(name: String): Long =
        FFmpegJni.formatFindOutputFormat(name)

    public actual fun inputFormatName(format: Long): String? = FFmpegJni.inputFormatName(format)
    public actual fun outputFormatName(format: Long): String? = FFmpegJni.outputFormatName(format)

    public actual fun inputOpen(url: String, dict: Long): Long = FFmpegJni.inputOpen(url, dict)
    public actual fun inputOpenFormat(url: String, formatName: String, dict: Long): Long =
        FFmpegJni.inputOpenFormat(url, formatName, dict)
    public actual fun inputOpenAvio(avio: Long, formatName: String?, dict: Long): Long =
        FFmpegJni.inputOpenAvio(avio, formatName, dict)
    public actual fun inputFindStreamInfo(ctx: Long, dict: Long): Int =
        FFmpegJni.inputFindStreamInfo(ctx, dict)

    public actual fun inputClose(ctx: Long): Unit = FFmpegJni.inputClose(ctx)
    public actual fun inputReadFrame(ctx: Long, packet: Long): Int =
        FFmpegJni.inputReadFrame(ctx, packet)

    public actual fun inputSeek(ctx: Long, streamIndex: Int, timestamp: Long, flags: Int): Int =
        FFmpegJni.inputSeek(ctx, streamIndex, timestamp, flags)

    public actual fun formatNbStreams(ctx: Long): Int = FFmpegJni.formatNbStreams(ctx)
    public actual fun formatGetStream(ctx: Long, index: Int): Long =
        FFmpegJni.formatGetStream(ctx, index)

    public actual fun formatStartTime(ctx: Long): Long = FFmpegJni.formatStartTime(ctx)
    public actual fun formatDuration(ctx: Long): Long = FFmpegJni.formatDuration(ctx)
    public actual fun formatName(ctx: Long): String? = FFmpegJni.formatName(ctx)

    public actual fun outputOpen(formatName: String, filename: String): Long =
        FFmpegJni.outputOpen(formatName, filename)
    public actual fun outputOpenAvio(formatName: String, avio: Long): Long =
        FFmpegJni.outputOpenAvio(formatName, avio)

    public actual fun outputWriteHeader(ctx: Long, dict: Long): Int =
        FFmpegJni.outputWriteHeader(ctx, dict)

    public actual fun outputWritePacket(ctx: Long, packet: Long): Int =
        FFmpegJni.outputWritePacket(ctx, packet)

    public actual fun outputWriteTrailer(ctx: Long): Int = FFmpegJni.outputWriteTrailer(ctx)
    public actual fun outputClose(ctx: Long): Unit = FFmpegJni.outputClose(ctx)

    public actual fun formatNewStream(ctx: Long, codec: Long): Long =
        FFmpegJni.formatNewStream(ctx, codec)

    public actual fun streamIndex(stream: Long): Int = FFmpegJni.streamIndex(stream)
    public actual fun streamTimeBase(stream: Long): Long = FFmpegJni.streamTimeBase(stream)
    public actual fun streamSetTimeBase(stream: Long, num: Int, den: Int): Int =
        FFmpegJni.streamSetTimeBase(stream, num, den)

    public actual fun streamDuration(stream: Long): Long = FFmpegJni.streamDuration(stream)
    public actual fun streamAvgFrameRate(stream: Long): Long =
        FFmpegJni.streamAvgFrameRate(stream)

    public actual fun streamCodecpar(stream: Long): Long = FFmpegJni.streamCodecpar(stream)
    public actual fun streamSetCodecpar(stream: Long, par: Long): Int =
        FFmpegJni.streamSetCodecpar(stream, par)

    public actual fun avioAlloc(
        bufferSize: Int,
        writeFlag: Boolean,
        read: AvioReadHandler?,
        write: AvioWriteHandler?,
        seek: AvioSeekHandler?,
    ): Long = FFmpegJni.avioAlloc(bufferSize, writeFlag, read, write, seek)
    public actual fun avioFree(avio: Long): Unit = FFmpegJni.avioFree(avio)
    public actual fun avioFlush(avio: Long): Unit = FFmpegJni.avioFlush(avio)
    public actual fun avioOpen(url: String, flags: Int, dict: Long): Long =
        FFmpegJni.avioOpen(url, flags, dict)

    public actual fun avioClose(avio: Long): Unit = FFmpegJni.avioClose(avio)
    public actual fun avioRead(avio: Long, out: ByteArray): Int = FFmpegJni.avioRead(avio, out)
    public actual fun avioWrite(avio: Long, data: ByteArray): Int = FFmpegJni.avioWrite(avio, data)
    public actual fun avioSeek(avio: Long, offset: Long, whence: Int): Long =
        FFmpegJni.avioSeek(avio, offset, whence)

    public actual fun avioTell(avio: Long): Long = FFmpegJni.avioTell(avio)
    public actual fun avioSize(avio: Long): Long = FFmpegJni.avioSize(avio)
    public actual fun avioFeof(avio: Long): Boolean = FFmpegJni.avioFeof(avio)
    public actual fun avioError(avio: Long): Int = FFmpegJni.avioError(avio)
    public actual fun avioOpenDynBuf(): Long = FFmpegJni.avioOpenDynBuf()
    public actual fun avioCloseDynBuf(avio: Long): Long = FFmpegJni.avioCloseDynBuf(avio)
    public actual fun avioDynBufSize(buf: Long): Int = FFmpegJni.avioDynBufSize(buf)
    public actual fun avioDynBufCopy(buf: Long, out: ByteArray): Int =
        FFmpegJni.avioDynBufCopy(buf, out)

    public actual fun avioDynBufFree(buf: Long): Unit = FFmpegJni.avioDynBufFree(buf)
    public actual fun formatNetworkInit(): Int = FFmpegJni.formatNetworkInit()
    public actual fun formatNetworkDeinit(): Unit = FFmpegJni.formatNetworkDeinit()
    public actual fun formatSeekFile(
        ctx: Long,
        streamIndex: Int,
        minTs: Long,
        ts: Long,
        maxTs: Long,
        flags: Int,
    ): Int = FFmpegJni.formatSeekFile(ctx, streamIndex, minTs, ts, maxTs, flags)

    public actual fun outputWriteFrame(ctx: Long, packet: Long): Int =
        FFmpegJni.outputWriteFrame(ctx, packet)

    public actual fun formatFindBestStream(ctx: Long, type: Int, wanted: Int, related: Int): Int =
        FFmpegJni.formatFindBestStream(ctx, type, wanted, related)

    public actual fun formatFlush(ctx: Long): Int = FFmpegJni.formatFlush(ctx)
    public actual fun formatMetadataCount(ctx: Long): Int = FFmpegJni.formatMetadataCount(ctx)
    public actual fun formatMetadataKeyAt(ctx: Long, index: Int): String? =
        FFmpegJni.formatMetadataKeyAt(ctx, index)

    public actual fun formatMetadataValueAt(ctx: Long, index: Int): String? =
        FFmpegJni.formatMetadataValueAt(ctx, index)

    public actual fun formatMetadataGet(ctx: Long, key: String): String? =
        FFmpegJni.formatMetadataGet(ctx, key)

    public actual fun formatMetadataSet(ctx: Long, key: String, value: String?): Int =
        FFmpegJni.formatMetadataSet(ctx, key, value)

    public actual fun streamMetadataCount(stream: Long): Int = FFmpegJni.streamMetadataCount(stream)
    public actual fun streamMetadataKeyAt(stream: Long, index: Int): String? =
        FFmpegJni.streamMetadataKeyAt(stream, index)

    public actual fun streamMetadataValueAt(stream: Long, index: Int): String? =
        FFmpegJni.streamMetadataValueAt(stream, index)

    public actual fun streamMetadataGet(stream: Long, key: String): String? =
        FFmpegJni.streamMetadataGet(stream, key)

    public actual fun streamMetadataSet(stream: Long, key: String, value: String?): Int =
        FFmpegJni.streamMetadataSet(stream, key, value)

    public actual fun filterFindByName(name: String): Long = FFmpegJni.filterFindByName(name)
    public actual fun filterName(filter: Long): String? = FFmpegJni.filterName(filter)
    public actual fun filterDescription(filter: Long): String? =
        FFmpegJni.filterDescription(filter)

    public actual fun filterCount(): Int = FFmpegJni.filterCount()
    public actual fun filterNameAt(index: Int): String? = FFmpegJni.filterNameAt(index)
    public actual fun filterDescriptionAt(index: Int): String? =
        FFmpegJni.filterDescriptionAt(index)

    public actual fun graphAlloc(): Long = FFmpegJni.graphAlloc()
    public actual fun graphFree(graph: Long): Unit = FFmpegJni.graphFree(graph)
    public actual fun graphCreateFilter(
        graph: Long,
        name: String,
        instanceName: String,
        args: String?,
    ): Long = FFmpegJni.graphCreateFilter(graph, name, instanceName, args)

    public actual fun graphLink(src: Long, srcPad: Int, dst: Long, dstPad: Int): Int =
        FFmpegJni.graphLink(src, srcPad, dst, dstPad)

    public actual fun graphConfig(graph: Long): Int = FFmpegJni.graphConfig(graph)
    public actual fun graphParse(graph: Long, filters: String): Int =
        FFmpegJni.graphParse(graph, filters)

    public actual fun graphGetFilter(graph: Long, name: String): Long =
        FFmpegJni.graphGetFilter(graph, name)

    public actual fun graphDump(graph: Long): String? = FFmpegJni.graphDump(graph)
    public actual fun graphSegmentParse(graph: Long, filters: String): Long =
        FFmpegJni.graphSegmentParse(graph, filters)

    public actual fun graphSegmentCreateFilters(segment: Long): Int =
        FFmpegJni.graphSegmentCreateFilters(segment)

    public actual fun graphSegmentApplyOpts(segment: Long): Int =
        FFmpegJni.graphSegmentApplyOpts(segment)

    public actual fun graphSegmentInit(segment: Long): Int = FFmpegJni.graphSegmentInit(segment)
    public actual fun graphSegmentLink(segment: Long): Int = FFmpegJni.graphSegmentLink(segment)
    public actual fun graphSegmentApply(segment: Long): Int = FFmpegJni.graphSegmentApply(segment)
    public actual fun graphSegmentFree(segment: Long): Unit = FFmpegJni.graphSegmentFree(segment)
    public actual fun buffersrcAddFrame(src: Long, frame: Long): Int =
        FFmpegJni.buffersrcAddFrame(src, frame)

    public actual fun buffersrcAddFrameFlags(src: Long, frame: Long, flags: Int): Int =
        FFmpegJni.buffersrcAddFrameFlags(src, frame, flags)

    public actual fun buffersinkGetFrame(sink: Long, frame: Long): Int =
        FFmpegJni.buffersinkGetFrame(sink, frame)

    public actual fun buffersinkGetFrameFlags(sink: Long, frame: Long, flags: Int): Int =
        FFmpegJni.buffersinkGetFrameFlags(sink, frame, flags)

    public actual fun buffersinkGetSamples(sink: Long, frame: Long, nbSamples: Int): Int =
        FFmpegJni.buffersinkGetSamples(sink, frame, nbSamples)

    public actual fun buffersinkMediaType(sink: Long): Int = FFmpegJni.buffersinkMediaType(sink)
    public actual fun buffersinkFormat(sink: Long): Int = FFmpegJni.buffersinkFormat(sink)
    public actual fun buffersinkTimeBase(sink: Long): Long = FFmpegJni.buffersinkTimeBase(sink)
    public actual fun buffersinkFrameRate(sink: Long): Long = FFmpegJni.buffersinkFrameRate(sink)
    public actual fun buffersinkWidth(sink: Long): Int = FFmpegJni.buffersinkWidth(sink)
    public actual fun buffersinkHeight(sink: Long): Int = FFmpegJni.buffersinkHeight(sink)
    public actual fun buffersinkSampleRate(sink: Long): Int = FFmpegJni.buffersinkSampleRate(sink)
    public actual fun buffersinkChannels(sink: Long): Int = FFmpegJni.buffersinkChannels(sink)
    public actual fun buffersinkSampleAspectRatio(sink: Long): Long =
        FFmpegJni.buffersinkSampleAspectRatio(sink)

    public actual fun buffersinkGetChLayout(sink: Long): Long =
        FFmpegJni.buffersinkGetChLayout(sink)

    public actual fun swsGetContext(
        srcWidth: Int,
        srcHeight: Int,
        srcFormat: Int,
        dstWidth: Int,
        dstHeight: Int,
        dstFormat: Int,
        flags: Int,
    ): Long = FFmpegJni.swsGetContext(
        srcWidth,
        srcHeight,
        srcFormat,
        dstWidth,
        dstHeight,
        dstFormat,
        flags,
    )

    public actual fun swsFreeContext(ctx: Long): Unit = FFmpegJni.swsFreeContext(ctx)
    public actual fun swsScaleFrame(ctx: Long, dst: Long, src: Long): Int =
        FFmpegJni.swsScaleFrame(ctx, dst, src)

    public actual fun swsScaleRaw(ctx: Long, dst: Long, src: Long): Int =
        FFmpegJni.swsScaleRaw(ctx, dst, src)

    public actual fun swsFrameStart(ctx: Long, dst: Long, src: Long): Int =
        FFmpegJni.swsFrameStart(ctx, dst, src)

    public actual fun swsFrameSetup(ctx: Long, dst: Long, src: Long): Int =
        FFmpegJni.swsFrameSetup(ctx, dst, src)

    public actual fun swsFrameEnd(ctx: Long): Unit = FFmpegJni.swsFrameEnd(ctx)
    public actual fun swsSendSlice(ctx: Long, start: Int, height: Int): Int =
        FFmpegJni.swsSendSlice(ctx, start, height)

    public actual fun swsReceiveSlice(ctx: Long, start: Int, height: Int): Int =
        FFmpegJni.swsReceiveSlice(ctx, start, height)

    public actual fun swsReceiveSliceAlignment(ctx: Long): Int =
        FFmpegJni.swsReceiveSliceAlignment(ctx)

    public actual fun swsIsSupportedInput(format: Int): Int = FFmpegJni.swsIsSupportedInput(format)
    public actual fun swsIsSupportedOutput(format: Int): Int =
        FFmpegJni.swsIsSupportedOutput(format)

    public actual fun swsIsSupportedEndianness(format: Int): Int =
        FFmpegJni.swsIsSupportedEndianness(format)

    public actual fun swsTestFormat(format: Int, output: Int): Int =
        FFmpegJni.swsTestFormat(format, output)

    public actual fun swsTestColorspace(colorspace: Int, output: Int): Int =
        FFmpegJni.swsTestColorspace(colorspace, output)

    public actual fun swsTestPrimaries(primaries: Int, output: Int): Int =
        FFmpegJni.swsTestPrimaries(primaries, output)

    public actual fun swsTestTransfer(transfer: Int, output: Int): Int =
        FFmpegJni.swsTestTransfer(transfer, output)

    public actual fun swsTestFrame(frame: Long, output: Int): Int =
        FFmpegJni.swsTestFrame(frame, output)

    public actual fun swsGetColorspace(ctx: Long, out: ByteArray): Int =
        FFmpegJni.swsGetColorspace(ctx, out)

    public actual fun swsSetColorspace(
        ctx: Long,
        srcRange: Int,
        dstRange: Int,
        brightness: Int,
        contrast: Int,
        saturation: Int,
    ): Int = FFmpegJni.swsSetColorspace(ctx, srcRange, dstRange, brightness, contrast, saturation)

    public actual fun swrAllocSetOpts(
        outSampleRate: Int,
        outFormat: Int,
        outChannels: Int,
        inSampleRate: Int,
        inFormat: Int,
        inChannels: Int,
    ): Long = FFmpegJni.swrAllocSetOpts(
        outSampleRate,
        outFormat,
        outChannels,
        inSampleRate,
        inFormat,
        inChannels,
    )

    public actual fun swrAllocSetOpts2(
        outLayout: Long,
        outFormat: Int,
        outSampleRate: Int,
        inLayout: Long,
        inFormat: Int,
        inSampleRate: Int,
    ): Long = FFmpegJni.swrAllocSetOpts2(
        outLayout,
        outFormat,
        outSampleRate,
        inLayout,
        inFormat,
        inSampleRate,
    )

    public actual fun swrInit(ctx: Long): Int = FFmpegJni.swrInit(ctx)
    public actual fun swrIsInitialized(ctx: Long): Boolean = FFmpegJni.swrIsInitialized(ctx)
    public actual fun swrClose(ctx: Long): Unit = FFmpegJni.swrClose(ctx)
    public actual fun swrConvert(
        ctx: Long,
        outFrame: Long,
        outCount: Int,
        inFrame: Long,
        inCount: Int,
    ): Int = FFmpegJni.swrConvert(ctx, outFrame, outCount, inFrame, inCount)

    public actual fun swrConvertFrame(ctx: Long, out: Long, input: Long): Int =
        FFmpegJni.swrConvertFrame(ctx, out, input)

    public actual fun swrOutSamples(ctx: Long, inSamples: Int): Int =
        FFmpegJni.swrOutSamples(ctx, inSamples)

    public actual fun swrGetDelay(ctx: Long, base: Long): Long = FFmpegJni.swrGetDelay(ctx, base)
    public actual fun swrSetCompensation(ctx: Long, sampleDelta: Int, compensationDistance: Int): Int =
        FFmpegJni.swrSetCompensation(ctx, sampleDelta, compensationDistance)

    public actual fun swrSetChannelMapping(ctx: Long, map: ByteArray, count: Int): Int =
        FFmpegJni.swrSetChannelMapping(ctx, map, count)

    public actual fun swrDropOutput(ctx: Long, count: Int): Int =
        FFmpegJni.swrDropOutput(ctx, count)

    public actual fun swrInjectSilence(ctx: Long, count: Int): Int =
        FFmpegJni.swrInjectSilence(ctx, count)

    public actual fun swrNextPts(ctx: Long, pts: Long): Long = FFmpegJni.swrNextPts(ctx, pts)
    public actual fun swrConfigFrame(ctx: Long, outFrame: Long, inFrame: Long): Int =
        FFmpegJni.swrConfigFrame(ctx, outFrame, inFrame)

    public actual fun swrFree(ctx: Long): Unit = FFmpegJni.swrFree(ctx)

    public actual fun deviceRegisterAll(): Unit = FFmpegJni.deviceRegisterAll()
    public actual fun deviceListInputSources(device: Long, deviceName: String?, dict: Long): Long =
        FFmpegJni.deviceListInputSources(device, deviceName, dict)

    public actual fun deviceListOutputSinks(device: Long, deviceName: String?, dict: Long): Long =
        FFmpegJni.deviceListOutputSinks(device, deviceName, dict)

    public actual fun deviceListDevices(formatCtx: Long): Long =
        FFmpegJni.deviceListDevices(formatCtx)

    public actual fun deviceListFree(list: Long): Unit = FFmpegJni.deviceListFree(list)
    public actual fun deviceListCount(list: Long): Int = FFmpegJni.deviceListCount(list)
    public actual fun deviceListDefault(list: Long): Int = FFmpegJni.deviceListDefault(list)
    public actual fun deviceListName(list: Long, index: Int): String? =
        FFmpegJni.deviceListName(list, index)

    public actual fun deviceListDescription(list: Long, index: Int): String? =
        FFmpegJni.deviceListDescription(list, index)

    public actual fun deviceListMediaTypeCount(list: Long, index: Int): Int =
        FFmpegJni.deviceListMediaTypeCount(list, index)

    public actual fun deviceListMediaTypeAt(list: Long, index: Int, mediaIndex: Int): Int =
        FFmpegJni.deviceListMediaTypeAt(list, index, mediaIndex)

    public actual fun deviceAppToDevControlMessage(ctx: Long, type: Int, data: ByteArray): Int =
        FFmpegJni.deviceAppToDevControlMessage(ctx, type, data)

    public actual fun deviceDevToAppControlMessage(ctx: Long, type: Int, data: ByteArray): Int =
        FFmpegJni.deviceDevToAppControlMessage(ctx, type, data)

    public actual fun deviceConfiguration(): String? = FFmpegJni.deviceConfiguration()
    public actual fun deviceLicense(): String? = FFmpegJni.deviceLicense()

    // ==================== P2: libavutil hash, encoding, file ====================

    public actual fun md5Alloc(): Long = FFmpegJni.md5Alloc()
    public actual fun md5Free(ctx: Long): Unit = FFmpegJni.md5Free(ctx)
    public actual fun md5Init(ctx: Long): Unit = FFmpegJni.md5Init(ctx)
    public actual fun md5Update(ctx: Long, data: ByteArray): Unit = FFmpegJni.md5Update(ctx, data)
    public actual fun md5Final(ctx: Long, out: ByteArray): Unit = FFmpegJni.md5Final(ctx, out)

    public actual fun shaAlloc(): Long = FFmpegJni.shaAlloc()
    public actual fun shaFree(ctx: Long): Unit = FFmpegJni.shaFree(ctx)
    public actual fun shaInit(ctx: Long, bits: Int): Int = FFmpegJni.shaInit(ctx, bits)
    public actual fun shaUpdate(ctx: Long, data: ByteArray): Unit = FFmpegJni.shaUpdate(ctx, data)
    public actual fun shaFinal(ctx: Long, out: ByteArray): Unit = FFmpegJni.shaFinal(ctx, out)

    public actual fun sha512Alloc(): Long = FFmpegJni.sha512Alloc()
    public actual fun sha512Free(ctx: Long): Unit = FFmpegJni.sha512Free(ctx)
    public actual fun sha512Init(ctx: Long, bits: Int): Int = FFmpegJni.sha512Init(ctx, bits)
    public actual fun sha512Update(ctx: Long, data: ByteArray): Unit =
        FFmpegJni.sha512Update(ctx, data)

    public actual fun sha512Final(ctx: Long, out: ByteArray): Unit = FFmpegJni.sha512Final(ctx, out)

    public actual fun hmacAlloc(type: Int): Long = FFmpegJni.hmacAlloc(type)
    public actual fun hmacFree(ctx: Long): Unit = FFmpegJni.hmacFree(ctx)
    public actual fun hmacInit(ctx: Long, key: ByteArray): Unit = FFmpegJni.hmacInit(ctx, key)
    public actual fun hmacUpdate(ctx: Long, data: ByteArray): Unit = FFmpegJni.hmacUpdate(ctx, data)
    public actual fun hmacFinal(ctx: Long, out: ByteArray): Int = FFmpegJni.hmacFinal(ctx, out)

    public actual fun crcCalc(id: Int, crc: Int, data: ByteArray): Int =
        FFmpegJni.crcCalc(id, crc, data)

    public actual fun crcCalcCustom(
        le: Int,
        bits: Int,
        poly: Int,
        crc: Int,
        data: ByteArray,
    ): Int = FFmpegJni.crcCalcCustom(le, bits, poly, crc, data)

    public actual fun adler32Update(adler: Int, data: ByteArray): Int =
        FFmpegJni.adler32Update(adler, data)

    public actual fun base64Encode(data: ByteArray, out: ByteArray): Int =
        FFmpegJni.base64Encode(data, out)

    public actual fun base64Decode(value: String, out: ByteArray): Int =
        FFmpegJni.base64Decode(value, out)

    public actual fun aesAlloc(): Long = FFmpegJni.aesAlloc()
    public actual fun aesFree(ctx: Long): Unit = FFmpegJni.aesFree(ctx)
    public actual fun aesInit(ctx: Long, key: ByteArray, keyBits: Int, decrypt: Boolean): Int =
        FFmpegJni.aesInit(ctx, key, keyBits, decrypt)

    public actual fun aesCrypt(ctx: Long, data: ByteArray, iv: ByteArray?): Int =
        FFmpegJni.aesCrypt(ctx, data, iv)

    public actual fun fileMap(path: String): Long = FFmpegJni.fileMap(path)
    public actual fun fileMapSize(mapping: Long): Int = FFmpegJni.fileMapSize(mapping)
    public actual fun fileMapCopy(mapping: Long, out: ByteArray): Int =
        FFmpegJni.fileMapCopy(mapping, out)

    public actual fun fileMapClose(mapping: Long): Unit = FFmpegJni.fileMapClose(mapping)

    // ==================== P2: libavutil hardware contexts ====================

    public actual fun hwdeviceFindType(name: String): Int = FFmpegJni.hwdeviceFindType(name)
    public actual fun hwdeviceTypeName(type: Int): String? = FFmpegJni.hwdeviceTypeName(type)
    public actual fun hwdeviceIterateTypes(prev: Int): Int = FFmpegJni.hwdeviceIterateTypes(prev)
    public actual fun hwdeviceCtxAlloc(type: Int): Long = FFmpegJni.hwdeviceCtxAlloc(type)
    public actual fun hwdeviceCtxInit(ref: Long): Int = FFmpegJni.hwdeviceCtxInit(ref)

    public actual fun hwdeviceCtxCreate(
        type: Int,
        device: String?,
        dict: Long,
        flags: Int,
    ): Long = FFmpegJni.hwdeviceCtxCreate(type, device, dict, flags)

    public actual fun hwdeviceCtxCreateDerived(type: Int, src: Long, flags: Int): Long =
        FFmpegJni.hwdeviceCtxCreateDerived(type, src, flags)

    public actual fun hwdeviceCtxCreateDerivedOpts(
        type: Int,
        src: Long,
        dict: Long,
        flags: Int,
    ): Long = FFmpegJni.hwdeviceCtxCreateDerivedOpts(type, src, dict, flags)

    public actual fun hwdeviceCtxRef(ref: Long): Long = FFmpegJni.hwdeviceCtxRef(ref)
    public actual fun hwdeviceCtxUnref(ref: Long): Unit = FFmpegJni.hwdeviceCtxUnref(ref)
    public actual fun hwdeviceCtxType(ref: Long): Int = FFmpegJni.hwdeviceCtxType(ref)

    public actual fun hwframeCtxAlloc(deviceRef: Long): Long =
        FFmpegJni.hwframeCtxAlloc(deviceRef)

    public actual fun hwframeCtxInit(ref: Long): Int = FFmpegJni.hwframeCtxInit(ref)
    public actual fun hwframeCtxUnref(ref: Long): Unit = FFmpegJni.hwframeCtxUnref(ref)
    public actual fun hwframeCtxGetInt(ref: Long, field: Int): Int =
        FFmpegJni.hwframeCtxGetInt(ref, field)

    public actual fun hwframeCtxSetInt(ref: Long, field: Int, value: Int): Int =
        FFmpegJni.hwframeCtxSetInt(ref, field, value)

    public actual fun hwframeGetBuffer(ctx: Long, frame: Long, flags: Int): Int =
        FFmpegJni.hwframeGetBuffer(ctx, frame, flags)

    public actual fun hwframeGetTransferBuffer(ctx: Long, frame: Long): Int =
        FFmpegJni.hwframeGetTransferBuffer(ctx, frame)

    public actual fun hwframeTransferData(dst: Long, src: Long, flags: Int): Int =
        FFmpegJni.hwframeTransferData(dst, src, flags)

    public actual fun hwframeMap(dst: Long, src: Long, flags: Int): Int =
        FFmpegJni.hwframeMap(dst, src, flags)

    public actual fun hwframeTransferFormatCount(ctx: Long, direction: Int): Int =
        FFmpegJni.hwframeTransferFormatCount(ctx, direction)

    public actual fun hwframeTransferFormatAt(ctx: Long, direction: Int, index: Int): Int =
        FFmpegJni.hwframeTransferFormatAt(ctx, direction, index)

    public actual fun hwframeCtxCreateDerived(
        format: Int,
        derivedDevice: Long,
        sourceFrames: Long,
        flags: Int,
    ): Long = FFmpegJni.hwframeCtxCreateDerived(format, derivedDevice, sourceFrames, flags)

    public actual fun hwdeviceConstraints(ref: Long): Long =
        FFmpegJni.hwdeviceConstraints(ref)

    public actual fun hwdeviceConstraintsGetInt(constraints: Long, field: Int): Int =
        FFmpegJni.hwdeviceConstraintsGetInt(constraints, field)

    public actual fun hwdeviceConstraintsFormatCount(constraints: Long, which: Int): Int =
        FFmpegJni.hwdeviceConstraintsFormatCount(constraints, which)

    public actual fun hwdeviceConstraintsFormatAt(
        constraints: Long,
        which: Int,
        index: Int,
    ): Int = FFmpegJni.hwdeviceConstraintsFormatAt(constraints, which, index)

    public actual fun hwdeviceConstraintsFree(constraints: Long): Unit =
        FFmpegJni.hwdeviceConstraintsFree(constraints)

    public actual fun frameSetHwFramesCtx(frame: Long, ref: Long): Int =
        FFmpegJni.frameSetHwFramesCtx(frame, ref)

    public actual fun frameGetHwFramesCtx(frame: Long): Long = FFmpegJni.frameGetHwFramesCtx(frame)
    public actual fun avctxSetHwDeviceCtx(ctx: Long, ref: Long): Int =
        FFmpegJni.avctxSetHwDeviceCtx(ctx, ref)

    public actual fun avctxGetHwDeviceCtx(ctx: Long): Long = FFmpegJni.avctxGetHwDeviceCtx(ctx)
    public actual fun avctxSetHwFramesCtx(ctx: Long, ref: Long): Int =
        FFmpegJni.avctxSetHwFramesCtx(ctx, ref)

    public actual fun avctxGetHwFramesCtx(ctx: Long): Long = FFmpegJni.avctxGetHwFramesCtx(ctx)

    // ==================== P2: libavcodec subtitles ====================

    public actual fun subtitleAlloc(): Long = FFmpegJni.subtitleAlloc()
    public actual fun subtitleFree(subtitle: Long): Unit = FFmpegJni.subtitleFree(subtitle)
    public actual fun subtitleClear(subtitle: Long): Unit = FFmpegJni.subtitleClear(subtitle)
    public actual fun subtitleDecode(
        avctx: Long,
        packet: Long,
        subtitle: Long,
        got: IntArray,
    ): Int = FFmpegJni.subtitleDecode(avctx, packet, subtitle, got)

    public actual fun subtitleEncode(avctx: Long, subtitle: Long, out: ByteArray): Int =
        FFmpegJni.subtitleEncode(avctx, subtitle, out)

    public actual fun subtitleGetInt(subtitle: Long, field: Int): Int =
        FFmpegJni.subtitleGetInt(subtitle, field)

    public actual fun subtitleSetInt(subtitle: Long, field: Int, value: Int): Unit =
        FFmpegJni.subtitleSetInt(subtitle, field, value)

    public actual fun subtitleGetPts(subtitle: Long): Long = FFmpegJni.subtitleGetPts(subtitle)
    public actual fun subtitleSetPts(subtitle: Long, pts: Long): Unit =
        FFmpegJni.subtitleSetPts(subtitle, pts)

    public actual fun subtitleRectCount(subtitle: Long): Int = FFmpegJni.subtitleRectCount(subtitle)
    public actual fun subtitleRectText(subtitle: Long, index: Int): String? =
        FFmpegJni.subtitleRectText(subtitle, index)

    public actual fun subtitleRectAss(subtitle: Long, index: Int): String? =
        FFmpegJni.subtitleRectAss(subtitle, index)

    public actual fun subtitleRectGetInt(subtitle: Long, index: Int, field: Int): Int =
        FFmpegJni.subtitleRectGetInt(subtitle, index, field)

    public actual fun subtitleRectLinesize(subtitle: Long, index: Int, plane: Int): Int =
        FFmpegJni.subtitleRectLinesize(subtitle, index, plane)

    public actual fun subtitleRectCopyData(
        subtitle: Long,
        index: Int,
        plane: Int,
        out: ByteArray,
    ): Int = FFmpegJni.subtitleRectCopyData(subtitle, index, plane, out)

    public actual fun subtitleAddRect(
        subtitle: Long,
        type: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
    ): Int = FFmpegJni.subtitleAddRect(subtitle, type, x, y, w, h)

    public actual fun subtitleRectSetText(subtitle: Long, index: Int, text: String?): Int =
        FFmpegJni.subtitleRectSetText(subtitle, index, text)

    public actual fun subtitleRectSetAss(subtitle: Long, index: Int, ass: String?): Int =
        FFmpegJni.subtitleRectSetAss(subtitle, index, ass)

    // ==================== P2: libavformat programs, chapters, stream groups ====================

    public actual fun formatNbPrograms(ctx: Long): Int = FFmpegJni.formatNbPrograms(ctx)
    public actual fun formatGetProgram(ctx: Long, index: Int): Long =
        FFmpegJni.formatGetProgram(ctx, index)

    public actual fun formatNbChapters(ctx: Long): Int = FFmpegJni.formatNbChapters(ctx)
    public actual fun formatGetChapter(ctx: Long, index: Int): Long =
        FFmpegJni.formatGetChapter(ctx, index)

    public actual fun formatNbStreamGroups(ctx: Long): Int = FFmpegJni.formatNbStreamGroups(ctx)
    public actual fun formatGetStreamGroup(ctx: Long, index: Int): Long =
        FFmpegJni.formatGetStreamGroup(ctx, index)

    public actual fun formatNewProgram(ctx: Long, id: Int): Long =
        FFmpegJni.formatNewProgram(ctx, id)

    public actual fun formatProgramAddStreamIndex(
        ctx: Long,
        programId: Int,
        streamIndex: Int,
    ): Int = FFmpegJni.formatProgramAddStreamIndex(ctx, programId, streamIndex)

    public actual fun formatFindProgramFromStream(
        ctx: Long,
        last: Long,
        streamIndex: Int,
    ): Long = FFmpegJni.formatFindProgramFromStream(ctx, last, streamIndex)

    public actual fun formatProgramCopy(
        dst: Long,
        src: Long,
        programId: Int,
        flags: Int,
    ): Int = FFmpegJni.formatProgramCopy(dst, src, programId, flags)

    public actual fun formatStreamGroupCreate(ctx: Long, type: Int, dict: Long): Long =
        FFmpegJni.formatStreamGroupCreate(ctx, type, dict)

    public actual fun streamGroupAddStream(group: Long, stream: Long): Int =
        FFmpegJni.streamGroupAddStream(group, stream)

    public actual fun streamGroupAddStreamGroup(group: Long, child: Long): Int =
        FFmpegJni.streamGroupAddStreamGroup(group, child)

    public actual fun streamGroupName(type: Int): String? = FFmpegJni.streamGroupName(type)
    public actual fun streamGroupGetInt(group: Long, field: Int): Int =
        FFmpegJni.streamGroupGetInt(group, field)

    public actual fun streamGroupSetInt(group: Long, field: Int, value: Int): Int =
        FFmpegJni.streamGroupSetInt(group, field, value)

    public actual fun streamGroupGetId(group: Long): Long = FFmpegJni.streamGroupGetId(group)
    public actual fun streamGroupSetId(group: Long, value: Long): Int =
        FFmpegJni.streamGroupSetId(group, value)

    public actual fun streamGroupMetadataCount(group: Long): Int =
        FFmpegJni.streamGroupMetadataCount(group)

    public actual fun streamGroupMetadataKeyAt(group: Long, index: Int): String? =
        FFmpegJni.streamGroupMetadataKeyAt(group, index)

    public actual fun streamGroupMetadataValueAt(group: Long, index: Int): String? =
        FFmpegJni.streamGroupMetadataValueAt(group, index)

    public actual fun streamGroupMetadataGet(group: Long, key: String): String? =
        FFmpegJni.streamGroupMetadataGet(group, key)

    public actual fun streamGroupMetadataSet(group: Long, key: String, value: String?): Int =
        FFmpegJni.streamGroupMetadataSet(group, key, value)

    public actual fun streamGroupEntryType(group: Long, index: Int): Int =
        FFmpegJni.streamGroupEntryType(group, index)

    public actual fun streamGroupEntryStream(group: Long, index: Int): Long =
        FFmpegJni.streamGroupEntryStream(group, index)

    public actual fun streamGroupEntryGroup(group: Long, index: Int): Long =
        FFmpegJni.streamGroupEntryGroup(group, index)

    public actual fun programGetInt(program: Long, field: Int): Int =
        FFmpegJni.programGetInt(program, field)

    public actual fun programSetInt(program: Long, field: Int, value: Int): Int =
        FFmpegJni.programSetInt(program, field, value)

    public actual fun programGetInt64(program: Long, field: Int): Long =
        FFmpegJni.programGetInt64(program, field)

    public actual fun programStreamCount(program: Long): Int = FFmpegJni.programStreamCount(program)
    public actual fun programStreamIndexAt(program: Long, index: Int): Int =
        FFmpegJni.programStreamIndexAt(program, index)

    public actual fun programMetadataCount(program: Long): Int =
        FFmpegJni.programMetadataCount(program)

    public actual fun programMetadataKeyAt(program: Long, index: Int): String? =
        FFmpegJni.programMetadataKeyAt(program, index)

    public actual fun programMetadataValueAt(program: Long, index: Int): String? =
        FFmpegJni.programMetadataValueAt(program, index)

    public actual fun programMetadataGet(program: Long, key: String): String? =
        FFmpegJni.programMetadataGet(program, key)

    public actual fun programMetadataSet(program: Long, key: String, value: String?): Int =
        FFmpegJni.programMetadataSet(program, key, value)

    public actual fun chapterGetId(chapter: Long): Long = FFmpegJni.chapterGetId(chapter)
    public actual fun chapterTimeBase(chapter: Long): Long = FFmpegJni.chapterTimeBase(chapter)
    public actual fun chapterGetStart(chapter: Long): Long = FFmpegJni.chapterGetStart(chapter)
    public actual fun chapterGetEnd(chapter: Long): Long = FFmpegJni.chapterGetEnd(chapter)
    public actual fun chapterMetadataCount(chapter: Long): Int =
        FFmpegJni.chapterMetadataCount(chapter)

    public actual fun chapterMetadataKeyAt(chapter: Long, index: Int): String? =
        FFmpegJni.chapterMetadataKeyAt(chapter, index)

    public actual fun chapterMetadataValueAt(chapter: Long, index: Int): String? =
        FFmpegJni.chapterMetadataValueAt(chapter, index)

    public actual fun chapterMetadataGet(chapter: Long, key: String): String? =
        FFmpegJni.chapterMetadataGet(chapter, key)

    public actual fun chapterMetadataSet(chapter: Long, key: String, value: String?): Int =
        FFmpegJni.chapterMetadataSet(chapter, key, value)
}
