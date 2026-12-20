/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.example.core

import cn.enaium.ffmpeg.AvBSFContext
import cn.enaium.ffmpeg.AvBitstreamFilter
import cn.enaium.ffmpeg.AvBufferRef
import cn.enaium.ffmpeg.AvBuffersinkFlag
import cn.enaium.ffmpeg.AvBuffersrcFlag
import cn.enaium.ffmpeg.AvChannelLayout
import cn.enaium.ffmpeg.AvCodec
import cn.enaium.ffmpeg.AvCodecContext
import cn.enaium.ffmpeg.AvCodecId
import cn.enaium.ffmpeg.AvCodecParameters
import cn.enaium.ffmpeg.AvCodecParser
import cn.enaium.ffmpeg.AvDevice
import cn.enaium.ffmpeg.AvError
import cn.enaium.ffmpeg.AvFilter
import cn.enaium.ffmpeg.AvFilterGraph
import cn.enaium.ffmpeg.AvFormat
import cn.enaium.ffmpeg.AvFormatContext
import cn.enaium.ffmpeg.AvFrame
import cn.enaium.ffmpeg.AvImage
import cn.enaium.ffmpeg.AvMediaType
import cn.enaium.ffmpeg.AvPacket
import cn.enaium.ffmpeg.AvPixelFormat
import cn.enaium.ffmpeg.AvRational
import cn.enaium.ffmpeg.AvSamples
import cn.enaium.ffmpeg.AvSampleFormat
import cn.enaium.ffmpeg.AvSeekFlag
import cn.enaium.ffmpeg.AvioContext
import cn.enaium.ffmpeg.AvioFlag
import cn.enaium.ffmpeg.AvioReadCallback
import cn.enaium.ffmpeg.AvioSeekCallback
import cn.enaium.ffmpeg.AvioSeekWhence
import cn.enaium.ffmpeg.AvioWriteCallback
import cn.enaium.ffmpeg.SwrContext
import cn.enaium.ffmpeg.Sws
import cn.enaium.ffmpeg.SwsContext
import cn.enaium.ffmpeg.SwsFlag

/**
 * Runnable examples for the low-level bindings added by the extended API
 * commit (`9c2ed31`).
 *
 * The camera example runs these examples headlessly with `--showcase` (JVM)
 * or `CAMERA_FFMPEG_SHOWCASE=1` (native). Each section is independent and
 * prints a short summary of the operation it performed. Environment-dependent
 * device discovery is wrapped so a build without a matching device backend
 * still runs all other sections.
 */
object ExtendedApiShowcase {
    fun run(log: (String) -> Unit = ::println) {
        log("== ffmpeg-kmp extended bindings showcase ==")
        buffersAndLayouts(log)
        imageAndSampleHelpers(log)
        val encoded = codecAndParserExamples(log)
        formatAndAvioExamples(encoded, log)
        filterExamples(log)
        swscaleExamples(log)
        swresampleExamples(log)
        deviceExamples(log)
        log("== showcase complete ==")
    }

    /** libavutil: AVBufferRef, AVChannelLayout. */
    private fun buffersAndLayouts(log: (String) -> Unit) {
        val original = ByteArray(16) { (it + 1).toByte() }
        val replacement = ByteArray(16) { (it + 32).toByte() }
        AvBufferRef.alloc(original.size).use { buffer ->
            buffer.writeBytes(original)
            buffer.ref().use { shared ->
                val sharedWritable = shared.isWritable
                shared.makeWritable()
                shared.writeBytes(replacement)
                check(buffer.readBytes().contentEquals(original))
                check(shared.readBytes().contentEquals(replacement))
                log(
                    "AvBufferRef: size=${buffer.size}, sharedWritable=$sharedWritable, " +
                        "afterMakeWritable=${shared.isWritable}, copy isolated",
                )
            }
        }

        AvChannelLayout.fromString("stereo").use { layout ->
            layout.copy().use { copy ->
                check(layout.compare(copy) == 0)
                log(
                    "AvChannelLayout: valid=${layout.isValid}, describe=${layout.describe()}, " +
                        "channels=${layout.channels}, first=${layout.channelAt(0)}, " +
                        "index=${layout.indexOf(layout.channelAt(0))}",
                )
            }
        }
        AvChannelLayout.default(6).use { layout ->
            log("AvChannelLayout.default(6): ${layout.describe()}, channels=${layout.channels}")
        }
    }

    /** libavutil: av_image_* and av_samples_* helpers. */
    private fun imageAndSampleHelpers(log: (String) -> Unit) {
        check(AvImage.isValidSize(64, 48))
        log(
            "AvImage: YUV420P=${AvImage.bufferSize(AvPixelFormat.YUV420P, 64, 48)} bytes, " +
                "linesize(RGBA,64)=${AvImage.linesize(AvPixelFormat.RGBA, 64)}, " +
                "bpp(RGB24)=${AvImage.bitsPerPixel(AvPixelFormat.RGB24)}",
        )
        log(
            "AvSamples: stereo S16 1024 samples=${AvSamples.bufferSize(2, 1024, AvSampleFormat.S16)} bytes, " +
                "FLTP planar=${AvSamples.isPlanar(AvSampleFormat.FLTP)}, " +
                "packed(FLTP)=${AvSamples.packedFormat(AvSampleFormat.FLTP)}, " +
                "S16->planar=${AvSamples.planarFormat(AvSampleFormat.S16)}",
        )
    }

    /**
     * libavcodec: options, AVPacket side data/reference operations,
     * AVBitStreamFilter, and AVCodecParser. Returns one encoded MPEG-4
     * packet for the muxing example below.
     */
    private fun codecAndParserExamples(log: (String) -> Unit): ByteArray {
        AvCodecContext.create(AvCodec.encoder("mpeg4")).use { context ->
            context.setOption("b", "200000")
            context.setOption("threads", 2L)
            log(
                "AvCodecContext options: b=${context.option("b")}, " +
                    "threads=${context.optionInt("threads")}",
            )
        }

        val encoded = encodeMpeg4Frame()
        log("AVCodec encode: mpeg4 packet=${encoded.size} bytes")

        AvPacket.create().use { source ->
            source.setData(ByteArray(16) { it.toByte() })
            source.pts = 42
            source.dts = 40
            source.duration = 1
            source.pos = 8
            source.setSideData(1, byteArrayOf(1, 2, 3, 4))
            log(
                "AvPacket: pts=${source.pts}, pos=${source.pos}, " +
                    "sideData[${AvPacket.sideDataName(1)}]=${source.sideData(1)?.size}",
            )
            source.clone().use { clone ->
                check(clone.pts == 42L)
                check(clone.sideData(1)?.contentEquals(byteArrayOf(1, 2, 3, 4)) == true)
                log("AvPacket.clone: size=${clone.size}, pts=${clone.pts}")
            }
            AvPacket.create().use { destination ->
                source.ref(destination)
                check(destination.sideData(1)?.size == 4)
                log("AvPacket.ref: destination size=${destination.size}, same pts=${destination.pts}")
                destination.unref()
            }

            source.makeWritable()
            source.makeRefcounted()
            source.removeSideData(1)
            check(source.sideData(1) == null)
            source.setSideData(2, ByteArray(0))
            check(source.sideData(2)?.isEmpty() == true)
            log("AvPacket: removed side data type 1; kept empty side data type 2")

            AvPacket.create().use { propsDestination ->
                source.copyProps(propsDestination)
                check(propsDestination.pts == source.pts)
                log("AvPacket.copyProps: pts=${propsDestination.pts}, sideData=${propsDestination.sideData(2)?.size}")
            }
            AvPacket.create().use { moveDestination ->
                source.moveRef(moveDestination)
                check(source.size == 0)
                check(moveDestination.size > 0)
                log("AvPacket.moveRef: moved ${moveDestination.size} bytes")
            }
        }

        val bitstreamFilter = AvBitstreamFilter.find("null")
        checkNotNull(bitstreamFilter)
        check(bitstreamFilter.name == "null")
        AvBSFContext.create(bitstreamFilter).use { bsf ->
            AvCodecParameters.create().use { parameters ->
                parameters.codecId = AvCodecId.MPEG4
                parameters.codecType = AvMediaType.VIDEO
                parameters.width = 32
                parameters.height = 32
                parameters.format = AvPixelFormat.YUV420P
                bsf.setCodecParameters(parameters)
            }
            bsf.init()
            AvPacket.create().use { packet ->
                packet.setData(encoded)
                packet.pts = 0
                bsf.sendPacket(packet)
            }
            var packets = 0
            var bytes = 0
            while (true) {
                val packet = bsf.receivePacket() ?: break
                packets++
                bytes += packet.size
                packet.close()
            }
            check(packets > 0)
            log("AvBSFContext(null): packets=$packets, bytes=$bytes")
            bsf.flush()
        }

        val decoder = AvCodec.decoder("mpeg4")
        AvCodecParser.create(decoder).use { parser ->
            AvCodecContext.create(decoder).use { context ->
                val parsed = parser.parse(encoded, context)
                val flushed = parser.parse(ByteArray(0), context)
                log(
                    "AvCodecParser: consumed=${parsed.consumed}/${encoded.size}, " +
                        "parsed=${parsed.data.size + flushed.data.size} bytes",
                )
            }
        }
        return encoded
    }

    /**
     * libavformat/libavio: dynamic buffers, custom AVIO callbacks, raw AVIO,
     * metadata, writeFrame, findBestStream, seekFile, flush and readFrame.
     */
    private fun formatAndAvioExamples(encoded: ByteArray, log: (String) -> Unit) {
        AvFormat.networkInit()
        AvFormat.networkDeinit()
        log("AvFormat: networkInit/networkDeinit completed")

        val dynamic = AvioContext.createDynamicBuffer().use { avio ->
            avio.write("dynamic-avio".encodeToByteArray())
            avio.flush()
            avio.finishDynamic()
        }
        log("AvioContext dynamic buffer: ${dynamic.size} bytes")

        AvioContext.open("data:text/plain;base64,ZmZtcGVnLWtobXA=", AvioFlag.READ).use { avio ->
            val buffer = ByteArray(32)
            val read = avio.read(buffer)
            check(read > 0)
            log("AvioContext.open(data:): ${buffer.decodeToString(0, read)}")
        }

        val outputBytes = mutableListOf<Byte>()
        AvioContext.create(
            bufferSize = 1024,
            write = true,
            writeCallback = AvioWriteCallback { data ->
                data.forEach { outputBytes.add(it) }
                data.size
            },
        ).use { outputAvio ->
            AvFormatContext.createOutput("mpegts", outputAvio).use { output ->
                output.setOption("flush_packets", 1L)
                log("AvFormatContext option: flush_packets=${output.optionInt("flush_packets")}")
                output.setMetadata("title", "ffmpeg-kmp extended showcase")
                output.setMetadata("temporary", "remove me")
                check(output.metadata("title") == "ffmpeg-kmp extended showcase")
                output.setMetadata("temporary", null)
                check(output.metadata("temporary") == null)
                log("AvFormatContext metadata: ${output.metadata()}")

                AvCodecParameters.create().use { parameters ->
                    parameters.codecId = AvCodecId.MPEG4
                    parameters.codecType = AvMediaType.VIDEO
                    parameters.width = 32
                    parameters.height = 32
                    parameters.format = AvPixelFormat.YUV420P
                    val stream = output.newStream()
                    stream.setCodecParameters(parameters)
                    stream.timeBase = AvRational(1, 25)
                    stream.setMetadata("language", "eng")
                    check(stream.metadata("language") == "eng")
                    log("AvStream metadata: ${stream.metadata()}")

                    output.writeHeader()
                    AvPacket.create().use { packet ->
                        packet.setData(encoded)
                        packet.streamIndex = stream.index
                        packet.pts = 0
                        packet.dts = 0
                        packet.duration = 1
                        output.writeFrame(packet)
                    }
                    output.writeTrailer()
                }
                outputAvio.flush()
            }
        }

        val muxed = outputBytes.toByteArray()
        check(muxed.isNotEmpty())
        log("Custom AVIO mux: ${muxed.size} bytes")

        InMemoryReader(muxed).let { reader ->
            AvioContext.create(
                bufferSize = 64,
                read = reader.read,
                seek = reader.seek,
            ).use { avio ->
                val header = ByteArray(8)
                val read = avio.read(header)
                val size = avio.size()
                val seek = avio.seek(0, AvioSeekWhence.SET)
                log(
                    "AvioContext raw: read=$read, tell=${avio.tell()}, size=$size, " +
                        "seek=$seek, feof=${avio.feof()}, error=${avio.error()}",
                )
            }
        }

        InMemoryReader(muxed).let { reader ->
            AvioContext.create(
                bufferSize = 1024,
                read = reader.read,
                seek = reader.seek,
            ).use { inputAvio ->
                AvFormatContext.openInput(inputAvio, "mpegts").use { input ->
                    input.findStreamInfo()
                    val stream = input.findBestStream(AvMediaType.VIDEO)
                    checkNotNull(stream)
                    log(
                        "AvFormatContext input: format=${input.formatName}, " +
                            "streams=${input.streams.size}, bestStream=${stream.index}",
                    )
                    val seek = runCatching {
                        input.seekFile(stream.index, 0, 0, 0, AvSeekFlag.BACKWARD)
                    }
                    log(
                        "AvFormatContext.seekFile: " +
                            seek.fold({ "ok" }, { error -> "unavailable (${error.message})" }),
                    )
                    input.flush()

                    var packets = 0
                    AvPacket.create().use { packet ->
                        while (input.readFrame(packet)) {
                            packets++
                            packet.unref()
                        }
                    }
                    log("AvFormatContext.readFrame: packets=$packets")
                }
            }
        }
    }

    /** libavfilter: enumeration, graph parsing, segments, sinks and flushing. */
    private fun filterExamples(log: (String) -> Unit) {
        val negate = AvFilter.find("negate")
        checkNotNull(negate)
        log(
            "AvFilter: find(negate)=${negate.name}, " +
                "total=${AvFilter.all().size}, description=${negate.description}",
        )

        AvFilterGraph.create().use { graph ->
            val scaler = graph.createFilter("scale", "scaler")
            scaler.setOption("w", "32")
            scaler.setOption("h", "24")
            val blur = graph.createFilter("gblur", "blur")
            blur.setOption("steps", 2L)
            blur.setOption("sigma", 1.5)
            log(
                "AvFilterContext options: w=${scaler.option("w")}, h=${scaler.option("h")}, " +
                    "steps=${blur.optionInt("steps")}, sigma=${blur.optionDouble("sigma")}",
            )
        }

        AvFilterGraph.create().use { graph ->
            graph.parse("color@src=c=red:s=32x24:r=10[out];[out]buffersink@sink")
            graph.configure()
            val sink = graph.getFilter("buffersink@sink")
            checkNotNull(sink)
            check(sink.instanceName == "buffersink@sink")
            graph.getFrame(sink, AvBuffersinkFlag.PEEK)?.use { frame ->
                log(
                    "AvFilterGraph.parse: instance=${sink.instanceName}, frame=${frame.width}x${frame.height}, " +
                        "mediaType=${graph.sinkMediaType(sink)}, format=${graph.sinkFormat(sink)}, " +
                        "timeBase=${graph.sinkTimeBase(sink)}, frameRate=${graph.sinkFrameRate(sink)}, " +
                        "sampleAspectRatio=${graph.sinkSampleAspectRatio(sink)}",
                )
            }
            graph.getFrame(sink)?.use { }
            log("AvFilterGraph.dump: firstLine=${graph.dump().lineSequence().firstOrNull()}")
        }

        AvFilterGraph.create().use { graph ->
            graph.createSegment("color@src=c=blue:s=24x16:r=25[out];[out]buffersink@sink").use { segment ->
                segment.createFilters()
                segment.applyOptions()
                segment.init()
                segment.link()
                segment.apply()
            }
            graph.configure()
            val sink = graph.getFilter("buffersink@sink")
            checkNotNull(sink)
            graph.getFrame(sink)?.use { frame ->
                log("AvFilterGraphSegment: created ${frame.width}x${frame.height} frame")
            }
        }

        AvFilterGraph.create().use { graph ->
            val source = graph.createFilter("anullsrc", "asrc", "r=48000:cl=stereo")
            val sink = graph.createFilter("abuffersink", "asink")
            graph.link(source, 0, sink, 0)
            graph.configure()
            val layout = graph.sinkChannelLayout(sink)
            try {
                log(
                    "Buffersink audio: sampleRate=${graph.sinkSampleRate(sink)}, " +
                        "channels=${graph.sinkChannels(sink)}, layout=${layout?.describe()}",
                )
            } finally {
                layout?.close()
            }
            graph.getSamples(sink, 1024)?.use { frame ->
                log("AvFilterGraph.getSamples: nb_samples=${frame.nbSamples}")
            }
        }

        AvFilterGraph.create().use { graph ->
            val source = graph.createFilter(
                "buffer",
                "in",
                "video_size=32x24:pix_fmt=0:time_base=1/25:pixel_aspect=1/1",
            )
            val sink = graph.createFilter("buffersink", "out")
            graph.link(source, 0, sink, 0)
            graph.configure()
            AvFrame.video(32, 24, AvPixelFormat.YUV420P).use { frame ->
                fillTestVideo(frame)
                graph.addFrameFlags(source, frame, AvBuffersrcFlag.NO_CHECK_FORMAT)
                graph.getFrame(sink)?.use { output ->
                    log("AvFilterGraph.addFrame: output=${output.width}x${output.height}")
                }
            }
            graph.flush(source)
            log("AvFilterGraph.flush: sent EOF to buffer source")
        }
    }

    /** libswscale: capability queries, colorspace details, raw scale and slices. */
    private fun swscaleExamples(log: (String) -> Unit) {
        log(
            "Sws: input(YUV420P)=${Sws.isSupportedInput(AvPixelFormat.YUV420P)}, " +
                "output(RGB24)=${Sws.isSupportedOutput(AvPixelFormat.RGB24)}, " +
                "endianness(RGB24)=${Sws.isSupportedEndianness(AvPixelFormat.RGB24)}, " +
                "testFormat=${Sws.testFormat(AvPixelFormat.YUV420P)}, " +
                "testColorspace=${Sws.testColorspace(1)}, " +
                "testPrimaries=${Sws.testPrimaries(1)}, testTransfer=${Sws.testTransfer(1)}",
        )
        testVideoFrame(64, 48).use { source ->
            check(Sws.testFrame(source))
            AvFrame.video(32, 24, AvPixelFormat.RGB24).use { destination ->
                SwsContext.create(
                    64, 48, AvPixelFormat.YUV420P,
                    32, 24, AvPixelFormat.RGB24,
                    SwsFlag.BILINEAR,
                ).use { scaler ->
                    val details = scaler.colorspaceDetails()
                    scaler.setColorspaceDetails(details)
                    val scaled = scaler.scaleRaw(destination, source)
                    scaler.frameSetup(destination, source)
                    log(
                        "SwsContext: colorspace=$details, scaleRaw=$scaled, " +
                            "frameSetup=ok, sliceAlignment=${scaler.receiveSliceAlignment()}",
                    )
                }
            }

            AvFrame.video(32, 24, AvPixelFormat.RGB24).use { destination ->
                SwsContext.create(
                    64, 48, AvPixelFormat.YUV420P,
                    32, 24, AvPixelFormat.RGB24,
                    SwsFlag.BILINEAR,
                ).use { scaler ->
                    scaler.frameStart(destination, source)
                    val alignment = scaler.receiveSliceAlignment()
                    scaler.sendSlice(0, source.height)
                    var row = 0
                    while (row < destination.height) {
                        val height = minOf(alignment, destination.height - row)
                        scaler.receiveSlice(row, height)
                        row += height
                    }
                    scaler.frameEnd()
                    log("SwsContext slices: sent ${source.height} rows, received ${destination.height} rows")
                }
            }
        }
    }

    /** libswresample: explicit layouts, raw conversion, mapping, delay and PTS. */
    private fun swresampleExamples(log: (String) -> Unit) {
        AvChannelLayout.fromString("stereo").use { inputLayout ->
            AvChannelLayout.default(2).use { outputLayout ->
                SwrContext.create(
                    inputLayout = inputLayout,
                    inputFormat = AvSampleFormat.S16,
                    inputSampleRate = 44_100,
                    outputLayout = outputLayout,
                    outputFormat = AvSampleFormat.FLTP,
                    outputSampleRate = 48_000,
                    initialize = false,
                ).use { resampler ->
                    AvFrame.audio(44_100, AvSampleFormat.S16, 1024, 2).use { input ->
                        input.writePlane(0, ByteArray(input.planeSize(0)))
                        AvFrame.audio(48_000, AvSampleFormat.FLTP, 2048, 2).use { output ->
                            resampler.configFrame(output, input)
                            resampler.setChannelMapping(intArrayOf(0, 1))
                            resampler.init()
                            val bound = resampler.outSamples(1024)
                            val converted = resampler.convertRaw(
                                output,
                                input,
                                outSamples = minOf(bound, output.nbSamples),
                            )
                            resampler.setCompensation(0, 1000)
                            resampler.dropOutput(8)
                            resampler.injectSilence(8)
                            log(
                                "SwrContext: initialized=${resampler.isInitialized}, " +
                                    "converted=$converted samples, outBound=$bound, " +
                                    "delay=${resampler.delay(48_000)}, nextPts=${resampler.nextPts(0)}",
                            )
                            resampler.closeContext()
                            check(!resampler.isInitialized)
                            resampler.init()
                            check(resampler.isInitialized)
                            log("SwrContext: closeContext + init reinitialized")
                        }
                    }
                }
            }
        }
    }

    /** libavdevice: registration, format lookup, discovery and control messages. */
    private fun deviceExamples(log: (String) -> Unit) {
        log("AvDevice: version=${AvDevice.versionString}")
        val lavfi = AvDevice.findInputFormat("lavfi")
        checkNotNull(lavfi)
        log("AvDevice.findInputFormat: ${lavfi.name}")

        val sources = runCatching { AvDevice.listInputSources("lavfi") }
        log(
            "AvDevice.listInputSources(lavfi): " +
                sources.fold(
                    { "${it.size} source(s)" },
                    { error -> "unavailable (${error.message})" },
                ),
        )
        val sinks = runCatching { AvDevice.listOutputSinks() }
        log(
            "AvDevice.listOutputSinks(): " +
                sinks.fold(
                    { "${it.size} sink(s)" },
                    { error -> "unavailable (${error.message})" },
                ),
        )

        val opened = runCatching {
            AvFormatContext.openInput("color=c=black:s=16x16:d=0.04", "lavfi").use { input ->
                val devices = runCatching { AvDevice.listDevices(input) }
                val appToDev = runCatching { AvDevice.sendAppToDevMessage(input, APP_TO_DEV_PAUSE) }
                val devToApp = runCatching { AvDevice.sendDevToAppMessage(input, DEV_TO_APP_NONE) }
                "devices=" + devices.fold(
                    { it.size.toString() },
                    { error -> "unavailable (${error.message})" },
                ) + ", appToDev=" + appToDev.fold(
                    { "ok" },
                    { error -> "unavailable (${error.message})" },
                ) + ", devToApp=" + devToApp.fold(
                    { "ok" },
                    { error -> "unavailable (${error.message})" },
                )
            }
        }
        log(
            "AvDevice lavfi context: " +
                opened.fold({ it }, { error -> "unavailable (${error.message})" }),
        )
    }

    private fun encodeMpeg4Frame(): ByteArray {
        AvCodecContext.create(AvCodec.encoder("mpeg4")).use { encoder ->
            encoder.width = 32
            encoder.height = 32
            encoder.pixelFormat = AvPixelFormat.YUV420P
            encoder.timeBase = AvRational(1, 25)
            encoder.bitRate = 200_000
            encoder.gopSize = 10
            encoder.maxBFrames = 0
            encoder.open()
            AvFrame.video(32, 32, AvPixelFormat.YUV420P).use { frame ->
                fillTestVideo(frame)
                encoder.sendFrame(frame)
            }
            var encoded: ByteArray? = null
            while (true) {
                val packet = encoder.receivePacket() ?: break
                try {
                    if (encoded == null) encoded = packet.data()
                } finally {
                    packet.close()
                }
            }
            if (encoded == null) {
                encoder.sendFrame(null)
                while (true) {
                    val packet = encoder.receivePacket() ?: break
                    try {
                        if (encoded == null) encoded = packet.data()
                    } finally {
                        packet.close()
                    }
                }
            }
            return encoded?.takeIf { it.isNotEmpty() } ?: error("mpeg4 encoder produced no packet")
        }
    }

    private fun testVideoFrame(width: Int, height: Int): AvFrame =
        AvFrame.video(width, height, AvPixelFormat.YUV420P).also(::fillTestVideo)

    private fun fillTestVideo(frame: AvFrame) {
        frame.writePlane(0, ByteArray(frame.planeSize(0)) { 16 })
        frame.writePlane(1, ByteArray(frame.planeSize(1)) { 128.toByte() })
        frame.writePlane(2, ByteArray(frame.planeSize(2)) { 128.toByte() })
    }

    /** Read/seek callbacks over an in-memory byte array. */
    private class InMemoryReader(private val data: ByteArray) {
        private var position = 0

        val read: AvioReadCallback = AvioReadCallback { buffer ->
            if (position >= data.size) {
                AvError.EOF
            } else {
                val count = minOf(buffer.size, data.size - position)
                data.copyInto(buffer, 0, position, position + count)
                position += count
                count
            }
        }

        val seek: AvioSeekCallback = AvioSeekCallback { offset, whence ->
            if ((whence and AvioSeekWhence.SIZE) != 0) {
                data.size.toLong()
            } else {
                val target = when (whence and 0xFFFF) {
                    AvioSeekWhence.SET -> offset
                    AvioSeekWhence.CUR -> position.toLong() + offset
                    AvioSeekWhence.END -> data.size.toLong() + offset
                    else -> -1L
                }
                if (target in 0..data.size) {
                    position = target.toInt()
                    target
                } else {
                    -1L
                }
            }
        }
    }

    // FFmpeg FourCC message values from libavdevice/avdevice.h.
    private const val APP_TO_DEV_PAUSE: Int = 0x50415520 // MKBETAG('P', 'A', 'U', ' ')
    private const val DEV_TO_APP_NONE: Int = 0x4E4F4E45 // MKBETAG('N', 'O', 'N', 'E')
}
