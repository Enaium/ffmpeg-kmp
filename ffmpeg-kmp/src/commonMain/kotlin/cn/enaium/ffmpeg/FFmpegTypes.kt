/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg

// One import surface for consumers of the aggregate artifact. The aliases live
// in the root package so `import cn.enaium.ffmpeg.*` is enough to use the whole
// binding.

public typealias AvException = cn.enaium.ffmpeg.avutil.AvException
public typealias AvError = cn.enaium.ffmpeg.avutil.AvError
public typealias AvRational = cn.enaium.ffmpeg.avutil.AvRational
public typealias AvDictionary = cn.enaium.ffmpeg.avutil.AvDictionary
public typealias AvFrame = cn.enaium.ffmpeg.avutil.AvFrame
public typealias AvPixelFormat = cn.enaium.ffmpeg.avutil.AvPixelFormat
public typealias AvSampleFormat = cn.enaium.ffmpeg.avutil.AvSampleFormat
public typealias AvLog = cn.enaium.ffmpeg.avutil.AvLog
public typealias AvLogLevel = cn.enaium.ffmpeg.avutil.AvLogLevel
public typealias AvBufferRef = cn.enaium.ffmpeg.avutil.AvBufferRef
public typealias AvChannelLayout = cn.enaium.ffmpeg.avutil.AvChannelLayout
public typealias AvImage = cn.enaium.ffmpeg.avutil.AvImage
public typealias AvSamples = cn.enaium.ffmpeg.avutil.AvSamples

public typealias AvCodec = cn.enaium.ffmpeg.avcodec.AvCodec
public typealias AvCodecContext = cn.enaium.ffmpeg.avcodec.AvCodecContext
public typealias AvCodecParameters = cn.enaium.ffmpeg.avcodec.AvCodecParameters
public typealias AvPacket = cn.enaium.ffmpeg.avcodec.AvPacket
public typealias AvBitstreamFilter = cn.enaium.ffmpeg.avcodec.AvBitstreamFilter
public typealias AvBSFContext = cn.enaium.ffmpeg.avcodec.AvBSFContext
public typealias AvCodecParser = cn.enaium.ffmpeg.avcodec.AvCodecParser
public typealias AvParserResult = cn.enaium.ffmpeg.avcodec.AvParserResult
public typealias AvCodecId = cn.enaium.ffmpeg.avcodec.AvCodecId
public typealias AvMediaType = cn.enaium.ffmpeg.avcodec.AvMediaType
public typealias AvPacketFlag = cn.enaium.ffmpeg.avcodec.AvPacketFlag

public typealias AvFormatContext = cn.enaium.ffmpeg.avformat.AvFormatContext
public typealias AvStream = cn.enaium.ffmpeg.avformat.AvStream
public typealias AvFormat = cn.enaium.ffmpeg.avformat.AvFormat
public typealias AvInputFormat = cn.enaium.ffmpeg.avformat.AvInputFormat
public typealias AvOutputFormat = cn.enaium.ffmpeg.avformat.AvOutputFormat
public typealias AvSeekFlag = cn.enaium.ffmpeg.avformat.AvSeekFlag
public typealias AvioContext = cn.enaium.ffmpeg.avformat.AvioContext
public typealias AvioReadCallback = cn.enaium.ffmpeg.avformat.AvioReadCallback
public typealias AvioWriteCallback = cn.enaium.ffmpeg.avformat.AvioWriteCallback
public typealias AvioSeekCallback = cn.enaium.ffmpeg.avformat.AvioSeekCallback
public typealias AvioSeekWhence = cn.enaium.ffmpeg.avformat.AvioSeekWhence
public typealias AvioFlag = cn.enaium.ffmpeg.avformat.AvioFlag

public typealias AvFilter = cn.enaium.ffmpeg.avfilter.AvFilter
public typealias AvFilterGraph = cn.enaium.ffmpeg.avfilter.AvFilterGraph
public typealias AvFilterContext = cn.enaium.ffmpeg.avfilter.AvFilterContext
public typealias AvFilterInfo = cn.enaium.ffmpeg.avfilter.AvFilterInfo
public typealias AvFilterGraphSegment = cn.enaium.ffmpeg.avfilter.AvFilterGraphSegment
public typealias AvBuffersrcFlag = cn.enaium.ffmpeg.avfilter.AvBuffersrcFlag
public typealias AvBuffersinkFlag = cn.enaium.ffmpeg.avfilter.AvBuffersinkFlag
public typealias Sws = cn.enaium.ffmpeg.swscale.Sws
public typealias SwsContext = cn.enaium.ffmpeg.swscale.SwsContext
public typealias SwsFlag = cn.enaium.ffmpeg.swscale.SwsFlag
public typealias SwsColorspaceDetails = cn.enaium.ffmpeg.swscale.SwsColorspaceDetails
public typealias Swr = cn.enaium.ffmpeg.swresample.Swr
public typealias SwrContext = cn.enaium.ffmpeg.swresample.SwrContext
public typealias AvDevice = cn.enaium.ffmpeg.avdevice.AvDevice
public typealias AvDeviceInfo = cn.enaium.ffmpeg.avdevice.AvDeviceInfo

public typealias AvMD5 = cn.enaium.ffmpeg.avutil.AvMD5
public typealias AvSHA = cn.enaium.ffmpeg.avutil.AvSHA
public typealias AvSHA512 = cn.enaium.ffmpeg.avutil.AvSHA512
public typealias AvHMAC = cn.enaium.ffmpeg.avutil.AvHMAC
public typealias AvHMACType = cn.enaium.ffmpeg.avutil.AvHMACType
public typealias AvCRC = cn.enaium.ffmpeg.avutil.AvCRC
public typealias AvAdler32 = cn.enaium.ffmpeg.avutil.AvAdler32
public typealias AvBase64 = cn.enaium.ffmpeg.avutil.AvBase64
public typealias AvAES = cn.enaium.ffmpeg.avutil.AvAES
public typealias AvFile = cn.enaium.ffmpeg.avutil.AvFile
public typealias AvFileMapping = cn.enaium.ffmpeg.avutil.AvFileMapping
public typealias AvHWDeviceType = cn.enaium.ffmpeg.avutil.AvHWDeviceType
public typealias AvHWDeviceContext = cn.enaium.ffmpeg.avutil.AvHWDeviceContext
public typealias AvHWFrameContext = cn.enaium.ffmpeg.avutil.AvHWFrameContext
public typealias AvHWFrameContextField = cn.enaium.ffmpeg.avutil.AvHWFrameContextField
public typealias AvHWFrameTransferDirection = cn.enaium.ffmpeg.avutil.AvHWFrameTransferDirection
public typealias AvHWFrameMapFlag = cn.enaium.ffmpeg.avutil.AvHWFrameMapFlag
public typealias AvHWConstraints = cn.enaium.ffmpeg.avutil.AvHWConstraints
public typealias AvHWConstraintsField = cn.enaium.ffmpeg.avutil.AvHWConstraintsField
public typealias AvSubtitle = cn.enaium.ffmpeg.avcodec.AvSubtitle
public typealias AvSubtitleRect = cn.enaium.ffmpeg.avcodec.AvSubtitleRect
public typealias AvSubtitleType = cn.enaium.ffmpeg.avcodec.AvSubtitleType
public typealias AvProgram = cn.enaium.ffmpeg.avformat.AvProgram
public typealias AvChapter = cn.enaium.ffmpeg.avformat.AvChapter
public typealias AvStreamGroup = cn.enaium.ffmpeg.avformat.AvStreamGroup
public typealias AvStreamGroupEntry = cn.enaium.ffmpeg.avformat.AvStreamGroupEntry
public typealias AvStreamGroupParamsType = cn.enaium.ffmpeg.avformat.AvStreamGroupParamsType
public typealias AvStreamGroupEntryType = cn.enaium.ffmpeg.avformat.AvStreamGroupEntryType
public typealias AvProgramCopyFlag = cn.enaium.ffmpeg.avformat.AvProgramCopyFlag
