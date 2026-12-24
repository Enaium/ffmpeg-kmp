# ffmpeg-kmp

Kotlin Multiplatform bindings for [FFmpeg](https://ffmpeg.org/) 9.1 on the
JVM, Android, Kotlin/Native, Android Native, Kotlin/JS and Kotlin/Wasm.

Version scheme: **1.0.3-fixed.9.1.0** — `1.0.3` is the KMP module version and
`9.1.0` is the pinned FFmpeg version.

> FFmpeg 9.0 removed `libpostproc` upstream, so no `libpostproc-kmp` artifact
> exists. The seven libraries shipped by FFmpeg 9.1 are bound.

## Artifacts

| Maven artifact | FFmpeg library |
|---|---|
| `cn.enaium.ffmpeg:ffmpeg-kmp:1.0.3-fixed.9.1.0` | aggregate: all seven bindings |
| `cn.enaium.ffmpeg:libavutil-kmp:1.0.3-fixed.9.1.0` | `libavutil` |
| `cn.enaium.ffmpeg:libavcodec-kmp:1.0.3-fixed.9.1.0` | `libavcodec` |
| `cn.enaium.ffmpeg:libavformat-kmp:1.0.3-fixed.9.1.0` | `libavformat` |
| `cn.enaium.ffmpeg:libavfilter-kmp:1.0.3-fixed.9.1.0` | `libavfilter` |
| `cn.enaium.ffmpeg:libswscale-kmp:1.0.3-fixed.9.1.0` | `libswscale` |
| `cn.enaium.ffmpeg:libswresample-kmp:1.0.3-fixed.9.1.0` | `libswresample` |
| `cn.enaium.ffmpeg:libavdevice-kmp:1.0.3-fixed.9.1.0` | `libavdevice` |

`ffmpeg-kmp` is the aggregate: it re-exports the seven library bindings and the
root-package type aliases. Each `lib*-kmp` artifact can also be used
independently.

## Supported platforms

| Platform | Kotlin targets |
|---|---|
| JVM | `jvm` |
| Android | `android` |
| Android Native | `androidNativeArm64`, `androidNativeArm32`, `androidNativeX64`, `androidNativeX86` |
| Linux | `linuxX64`, `linuxArm64` |
| Windows | `mingwX64` |
| macOS | `macosX64`, `macosArm64` |
| iOS | `iosX64`, `iosArm64`, `iosSimulatorArm64` |
| tvOS | `tvosX64`, `tvosArm64`, `tvosSimulatorArm64` |
| watchOS | `watchosX64`, `watchosArm64`, `watchosDeviceArm64`, `watchosSimulatorArm64` |
| Kotlin/JS | `js` |
| Kotlin/Wasm | `wasmJs` |

JVM dependencies resolve the matching native library for the host OS and
architecture automatically. Android packages `libffmpeg_jni.so` for
`arm64-v8a`, `armeabi-v7a`, `x86` and `x86_64`.

The bindings expose the encoders/decoders, muxers/demuxers, filters and
protocols built into FFmpeg. No optional codec or cryptography libraries
(x264, OpenSSL, zlib, …) are linked. macOS includes `avfoundation` and Windows
includes `dshow`.

Hardware acceleration is enabled per platform: VideoToolbox on macOS, iOS and
tvOS (not watchOS); MediaCodec on Android and Android Native; D3D11VA, D3D12VA
and DXVA2 plus MediaFoundation H.264 encoding on Windows. Native-architecture
Linux builds enable VAAPI when
`pkg-config` finds `libva >= 0.35` and `libva-drm` (CI installs `libva-dev`);
pass `-Pffmpeg.vaapi=false` to force software-only Linux artifacts.
VAAPI-enabled Linux artifacts link `libva-drm`/`libva`, so JVM consumers need
the runtime packages (`libva2`/`libva-drm2`) and Kotlin/Native consumers need
the development packages (`libva-dev`/`libva-drm`) when linking. Cross-compiled
`linuxArm64` stays software-only unless built on an arm64 Linux host with
those packages. WebAssembly has no hardware acceleration backend. Use
`AvHWDeviceType.all()` to query the compiled device types and
`AvHWDeviceContext.create(...)` to open one.

### Web targets

WebAssembly targets run FFmpeg in memory with no network access. The public API
is blocking on Node and in the browser just like on the other targets. FFmpeg
has no native file system in WebAssembly; `libavformat` uses an in-memory file
system exposed through `FFmpegWeb`:

```kotlin
import cn.enaium.ffmpeg.*
import kotlin.random.Random

val input = "input-" + Random.nextInt() + ".ts"
FFmpegWeb.writeFile(input, mediaBytes)

AvFormatContext.openInput(input, "mpegts").use { context ->
    context.findStreamInfo()
    // ... decode ...
}

// Recording lands in the same in-memory file system.
val recording = "record-" + Random.nextInt() + ".mp4"
AvFormatContext.createOutput("mp4", recording).use { /* mux packets */ }
val mp4 = FFmpegWeb.readFile(recording)
```

### npm packages

Plain JavaScript and TypeScript consumers can use FFmpeg from npm. Each FFmpeg
library has its own package, plus the aggregate package:

| npm package | initializer | exported C ABI |
|---|---|---|
| `@enaium/libavutil-kmp` | `initLibavutilKmp()` | libavutil + shared version/error helpers |
| `@enaium/libavcodec-kmp` | `initLibavcodecKmp()` | libavcodec + shared helpers |
| `@enaium/libavformat-kmp` | `initLibavformatKmp()` | libavformat + shared helpers |
| `@enaium/libavfilter-kmp` | `initLibavfilterKmp()` | libavfilter + shared helpers |
| `@enaium/libswscale-kmp` | `initLibswscaleKmp()` | libswscale + shared helpers |
| `@enaium/libswresample-kmp` | `initLibswresampleKmp()` | libswresample + shared helpers |
| `@enaium/libavdevice-kmp` | `initLibavdeviceKmp()` | libavdevice + shared helpers |
| `@enaium/ffmpeg-kmp` | `initFFmpegKmp()` | complete FFmpeg C ABI |

```bash
npm install @enaium/libavcodec-kmp
# or the complete runtime:
npm install @enaium/ffmpeg-kmp
```

```javascript
import { initLibavcodecKmp } from "@enaium/libavcodec-kmp";

const api = await initLibavcodecKmp();
const version = api.readString(
  api.callInt("fk_avcodec_version", 0, 0, 0, 0, 0, 0, 0),
);
```

Each package ships `ffmpeg_kmp.js`, `ffmpeg_kmp.wasm` and a loader. The
default initializer reads both files relative to the installed module; pass
`{ runtime, wasm }` to override either with a URL, path, `URL`, `Uint8Array` or
`ArrayBuffer`. The returned table exposes the `fk_*` C ABI through `callInt`,
`callDouble`, the string/byte helpers and the MEMFS helpers (`readFile`,
`writeFile`, `deleteFile`, `exists`). `addFunction(fn, signature)` and
`removeFunction(pointer)` expose Emscripten's function table for low-level
`fk_avio_alloc` callbacks.

## Using the library

```kotlin
dependencies {
    implementation("cn.enaium.ffmpeg:ffmpeg-kmp:1.0.3-fixed.9.1.0")
    // or only what you need:
    implementation("cn.enaium.ffmpeg:libavcodec-kmp:1.0.3-fixed.9.1.0")
    implementation("cn.enaium.ffmpeg:libavformat-kmp:1.0.3-fixed.9.1.0")
}
```

### Custom AVIO (memory and callbacks)

`AvioContext` supplies a custom `AVIOContext` backed by Kotlin callbacks, so
demuxing and muxing can work with memory buffers or application-defined IO
instead of a path:

```kotlin
import cn.enaium.ffmpeg.*

val output = mutableListOf<Byte>()
AvioContext.create(
    write = true,
    writeCallback = AvioWriteCallback { bytes ->
        bytes.forEach(output::add)
        bytes.size
    },
).use { avio ->
    AvFormatContext.createOutput("mpegts", avio).use { context ->
        // create streams before writeHeader()
        context.writeHeader()
        // context.writePacket(packet)
        context.writeTrailer()
        avio.flush()
    }
}

val data = output.toByteArray()
var position = 0
AvioContext.create(
    read = AvioReadCallback { buffer ->
        if (position >= data.size) {
            AvError.EOF
        } else {
            val count = minOf(buffer.size, data.size - position)
            data.copyInto(buffer, 0, position, position + count)
            position += count
            count
        }
    },
    seek = AvioSeekCallback { offset, whence ->
        val next = when (whence and 0xFFFF) {
            AvioSeekWhence.SET -> offset
            AvioSeekWhence.CUR -> position.toLong() + offset
            AvioSeekWhence.END -> data.size.toLong() + offset
            else -> -1L
        }
        if (whence == AvioSeekWhence.SIZE) data.size.toLong()
        else if (next in 0..data.size) { position = next.toInt(); next }
        else -1L
    },
).use { avio ->
    AvFormatContext.openInput(avio, "mpegts").use { context ->
        context.findStreamInfo()
        // read packets from context
    }
}
```

`read` fills the supplied buffer and returns the number of bytes read (or
`AvError.EOF`/another negative `AVERROR`). `writeCallback` must write the whole
buffer and return `buffer.size`, or return a negative error (partial returns are
treated as I/O errors). `seek` returns the new position or
`AvioSeekWhence.SIZE`. Close the `AvFormatContext` before closing its
`AvioContext`. When a custom `AVIOContext` is used, `AvFormatContext.close()`
does not free it. Closing a custom `AvioContext` flushes buffered writes, and
attempting to close it from inside its own callback throws
`IllegalStateException`.

### Decoding

```kotlin
import cn.enaium.ffmpeg.*

AvFormatContext.openInput("input.ts", "mpegts").use { input ->
    input.findStreamInfo()
    val stream = input.streams.first { it.codecParameters.codecType == AvMediaType.VIDEO }
    val decoder = AvCodec.decoder(stream.codecParameters.codecId)

    AvCodecContext.create(decoder).use { context ->
        context.applyParameters(stream.codecParameters)
        context.open()

        val packet = AvPacket.create()
        while (input.readFrame(packet)) {
            if (packet.streamIndex == stream.index) {
                context.sendPacket(packet)
                while (true) {
                    val frame = context.receiveFrame() ?: break
                    println("decoded ${frame.width}x${frame.height} ${AvPixelFormat.name(frame.format)}")
                    frame.close()
                }
            }
            packet.unref()
        }
        packet.close()
    }
}
```

Content probing misdetects short MPEG-TS files as MPEG-PS (FFmpeg scores both
formats), so pass the known demuxer name to `openInput(url, formatName)` when
the container is known.

### Encoding and muxing

```kotlin
import cn.enaium.ffmpeg.*

AvCodecContext.create(AvCodec.encoder("mpeg4")).use { encoder ->
    encoder.width = 1280
    encoder.height = 720
    encoder.pixelFormat = AvPixelFormat.YUV420P
    encoder.timeBase = AvRational(1, 25)
    encoder.bitRate = 4_000_000
    encoder.gopSize = 50
    encoder.open()

    AvFormatContext.createOutput("mpegts", "output.ts").use { output ->
        val stream = output.newStream(encoder)
        stream.codecParameters.copyFrom(encoder)
        stream.timeBase = encoder.timeBase
        output.writeHeader()

        AvFrame.video(1280, 720, AvPixelFormat.YUV420P).use { frame ->
            // write the Y/U/V planes into frame.writePlane(0..2)
            frame.pts = 0
            encoder.sendFrame(frame)
        }
        encoder.sendFrame(null)
        while (true) {
            val packet = encoder.receivePacket() ?: break
            packet.use {
                it.streamIndex = stream.index
                it.rescaleTs(encoder.timeBase, stream.timeBase)
                output.writePacket(it)
            }
        }
        output.writeTrailer()
    }
}
```

### Filters, scaling and resampling

```kotlin
AvFilterGraph.create().use { graph ->
    val source = graph.createFilter("color", "src", "c=red:s=320x240:r=25")
    val sink = graph.createFilter("buffersink", "sink")
    graph.link(source, 0, sink, 0)
    graph.configure()
    graph.getFrame(sink)?.use { frame ->
        println("filter produced ${frame.width}x${frame.height}")
    }
}

SwsContext.create(320, 240, AvPixelFormat.YUV420P, 160, 120, AvPixelFormat.RGBA)
    .use { scaler -> scaler.scale(destination, source) }

SwrContext.create(
    inputSampleRate = 44_100,
    inputFormat = AvSampleFormat.S16,
    inputChannels = 2,
    outputSampleRate = 48_000,
    outputFormat = AvSampleFormat.FLTP,
    outputChannels = 2,
).use { resampler -> resampler.convert(outputFrame, inputFrame) }
```

### Extended bindings

Beyond the high-level encode/decode/mux paths, each library exposes the
lower-level FFmpeg APIs:

- **libavutil** — `AvBufferRef` (allocation, refcounts, writable copies),
  `AvChannelLayout` (default/parsed layouts, descriptions, comparison),
  `AvImage`/`AvSamples` size and format helpers, and `av_opt_*` accessors via
  `setOption`/`option` on contexts. Hashes and encoding (`AvMD5`, `AvSHA`,
  `AvSHA512`, `AvHMAC`, `AvCRC`, `AvAdler32`, `AvBase64`, `AvAES`), mapped
  files (`AvFile`/`AvFileMapping`), and hardware acceleration contexts
  (`AvHWDeviceContext`, `AvHWFrameContext`, `AvHWConstraints`,
  `AvHWDeviceType`) including attachment to `AvCodecContext` and `AvFrame`.
- **libavcodec** — packet references, clone/copy, timestamps and typed side
  data (`setSideData`/`sideData`/`removeSideData`), `AvBSFContext`
  bitstream filters, `AvCodecParser`, subtitle decoding/encoding via
  `AvSubtitle`/`AvSubtitleRect` and `AvCodecContext.decodeSubtitle`/
  `encodeSubtitle`/`subtitleHeader`, and codec options.
- **libavformat** — `AvioContext` custom callbacks, `AvioContext.open()` and
  dynamic output buffers (`createDynamicBuffer()`/`finishDynamic()`),
  `AvFormat.networkInit()`, `seekFile()`, `findBestStream()`, `flush()`,
  `writeFrame()`, programs (`AvProgram`, `newProgram`,
  `findProgramFromStream`, `copyProgramFrom`), chapters (`AvChapter`),
  stream groups (`AvStreamGroup`, `newStreamGroup`), and context/stream
  metadata maps.
- **libavfilter** — filter lookup/enumeration (`AvFilter.find`/`all`),
  complete graph parsing (`graph.parse(...)`), instance lookup/dump,
  `AvFilterGraphSegment` create/apply steps, buffersrc flags/EOF flushing, and
  buffersink frame/sample sinks plus media type, dimensions, format, frame rate,
  time base, aspect ratio and channel-layout queries.
- **libswscale** — capability queries (`Sws.isSupported*`, `Sws.test*`),
  colorspace details, raw `sws_scale`, and slice-based frame processing.
- **libswresample** — resampler creation from explicit `AvChannelLayout`s,
  raw `swr_convert`, delay/next-PTS, compensation, channel mapping (create
  with `initialize = false` before `setChannelMapping`, then call `init()`),
  dropped output and silence injection.
- **libavdevice** — input/output device enumeration (`listInputSources`,
  `listOutputSinks`, `listDevices`) and `app_to_dev`/`dev_to_app` control
  messages.

```kotlin
// Context and stream metadata; pass null to remove a key.
context.setMetadata("title", "camera recording")
context.setMetadata("comment", null)

// Bitstream filters and parsers.
val bsf = AvBSFContext.create("null")
bsf.setCodecParameters(stream.codecParameters)
bsf.init()

AvCodecParser.create(codec).use { parser ->
    AvCodecContext.create(codec).use { codecContext ->
        val result = parser.parse(packetBytes, codecContext)
        // result.data is the parsed packet; result.consumed is the input prefix used.
        val remaining = packetBytes.copyOfRange(result.consumed, packetBytes.size)
    }
}

// Parse a labelled filtergraph and retrieve a named instance.
AvFilterGraph.create().use { graph ->
    graph.parse("color@src=red:s=320x240:r=25[out];[out]buffersink@sink")
    graph.configure()
    val sink = graph.getFilter("buffersink@sink")
    // graph.getFrame(sink)
}
```

All native objects implement `AutoCloseable` and are released by `use { }` /
`close()`. Packets written with `AvFormatContext.writePacket` are consumed by
the muxer; every other frame/packet stays owned by the caller.

### JDK native access

JDK 24+ prints a warning on `System.load`. Add
`--enable-native-access=ALL-UNNAMED` to the application's JVM arguments to
silence it (and to stay compatible with future JDKs that block restricted
methods by default).

## Examples

The example is a Kotlin Multiplatform camera application, structured like
[camera-kmp](https://github.com/Enaium/camera-kmp):

| Module | What it does |
|---|---|
| `examples:ffmpeg-core` | camera-kmp capture, test pattern, `swscale` scale + RGBA conversion, `avfilter` graph, `avcodec` encode/decode, `avformat` MP4 recording |
| `examples:camera-ffmpeg` | SDL3 + ImGui window for JVM, Kotlin/Native desktop, Android Native and Kotlin/Wasm browser, with live camera/filtered views and controls |
| `examples:camera-ffmpeg:android` | Android `SDLActivity` app that packages `libmain.so` for all four ABIs |

The runtime pipeline uses hardware H.264 encoding/decoding when the target
supports it (VideoToolbox, MediaCodec or MediaFoundation) and falls back to
software MPEG-4 otherwise:

```
camera-kmp I420 frame
  -> swscale (scale percentage)
  -> avfilter (none / flip / negate / gaussian blur / hue / edge detect)
  -> avcodec hardware H.264 encoder (software MPEG-4 fallback)
  -> avformat muxer (optional recording: MP4/Matroska/MOV/MPEG-TS/MPEG-PS/AVI/3GP)
  -> avcodec hardware H.264 decoder (software MPEG-4 fallback)
  -> swscale RGBA
  -> SDL streaming texture -> ImGui
```

The UI exposes resolution, camera/test-pattern source, a codec mode selector
(Hardware by default, Software fallback), filter, scale, bitrate, a record
checkbox and a container/muxer selector. The browser build starts with
the synthetic pattern; camera capture remains selectable when the page is
served over HTTPS/localhost. The example only offers filters that exist in an
LGPL build (`hflip`, `vflip`, `negate`, `gblur`, `hue`, `edgedetect`); GPL-only
filters such as `boxblur` and `eq` are not included. Recording files are written
under the process working directory on desktop and under the app-specific
external files directory on Android.

The low-level bindings are demonstrated in
`examples/ffmpeg-core/src/commonMain/kotlin/cn/enaium/ffmpeg/example/core/ExtendedApiShowcase.kt`:
`AvBufferRef`, `AvChannelLayout`, `AvImage`/`AvSamples`, packet side data and
references, bitstream filters, codec parsers, custom AVIO and dynamic buffers,
metadata, `seekFile`/`findBestStream`/`flush`, filter graph parsing and
segments, buffersink queries, swscale colorspace and slice APIs, swresample
layouts/raw conversion/compensation, and libavdevice discovery/control messages.
Run it without opening a window:

```bash
./gradlew :examples:camera-ffmpeg:jvmRun --args="--showcase"
# Native desktop entry point:
CAMERA_FFMPEG_SHOWCASE=1 ./gradlew :examples:camera-ffmpeg:runDebugExecutableMacosArm64
```

## License

The bindings are licensed under **LGPL-2.1-or-later**, matching an FFmpeg build
without GPL-only components. FFmpeg itself is licensed under the LGPL 2.1+; see
FFmpeg's `COPYING.LGPLv2.1` and `LICENSE.md`.
