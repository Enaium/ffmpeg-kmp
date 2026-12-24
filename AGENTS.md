# Developer Guide

This file holds repository, build, test, CI and publishing details for
contributors and coding agents. `README.md` is intentionally user-facing.

## Repository layout

- `ffmpeg/` — FFmpeg git submodule pinned to tag `n9.1` (FFmpeg 9.1.0).
- `jni/` — C ABI shim (`ffmpeg_kmp.c`), public C header
  (`include/ffmpeg_kmp.h`) and CMake build for the JNI library.
- `ffmpeg-kmp/` — aggregate binding module.
- `ffmpeg-kmp/bridge/` — shared JNI, Kotlin/Native cinterop and WebAssembly
  runtime. Published as `cn.enaium.ffmpeg:ffmpeg-kmp-bridge`.
- `libavutil-kmp/`, `libavcodec-kmp/`, `libavformat-kmp/`,
  `libavfilter-kmp/`, `libswscale-kmp/`, `libswresample-kmp/`,
  `libavdevice-kmp/` — individual per-library bindings.
- `examples/ffmpeg-core/` — camera capture, test pattern, scale, filter,
  encode/decode, muxing and recording pipeline.
- `examples/camera-ffmpeg/` — SDL3 + ImGui desktop/native/browser example.
- `examples/camera-ffmpeg/android/` — Android `SDLActivity` packaging.
- `.github/workflows/test.yml` / `publish.yml` — manual CI workflows.

FFmpeg is compiled from source for every target as static libraries with
programs and docs disabled and portable C kernels. Every target goes through the
same stable C ABI in `jni/include/ffmpeg_kmp.h`; the JNI bridge and
Kotlin/Native cinterop share its handle management, error codes and data
copying.

Custom AVIO is exposed through `fk_avio_alloc`/`fk_avio_free` and
`fk_input_open_avio`/`fk_output_open_avio` in the C ABI. The public Kotlin API
is `cn.enaium.ffmpeg.avformat.AvioContext` (re-exported by `ffmpeg-kmp`).
Each platform implements the bridge callbacks differently:

- JVM/Android: `ffmpeg_jni.c` caches global callback references and invokes
  them from C trampolines; exceptions in callbacks become `AVERROR(EIO)`.
- Kotlin/Native: `FFmpegNative.native.kt` dispatches through a callback-id map
  using `staticCFunction` trampolines attached to the merged static archive.
- JS/Wasm: `FFmpegWebGlue.kt` registers JS callback table entries with
  Emscripten `addFunction` and removes them in `unregisterAvio`. Kotlin callback
  data crosses as base64 strings; all Emscripten link commands must export
  `addFunction,removeFunction` and set `-sALLOW_TABLE_GROWTH=1`.

The `write flag`/`AVFMT_FLAG_CUSTOM_IO` ownership contract is important:
`AvFormatContext.close()` must not close a caller-supplied `AVIOContext`.
Opening input/output with custom AVIO sets `AVFMT_FLAG_CUSTOM_IO` in the shim;
the caller closes the format context first and then the `AvioContext`.

`ffmpeg-kmp` re-exports the seven library bindings and root-package type
aliases. Each `lib*-kmp` artifact contains its own API and depends on
`ffmpeg-kmp-bridge` plus the libraries it builds on. `ffmpeg-kmp-bridge` is
normally consumed transitively.

FFmpeg 9.0 removed `libpostproc` upstream, so there is no `libpostproc-kmp`
artifact. The seven libraries shipped by FFmpeg 9.1 are bound.

## Versioning

The current release is `1.0.3-fixed.9.1.0`:

- `1.0.3` — KMP module version (`kmpVersion` / `pinnedFfmpegVersion` in the root
  `build.gradle.kts` combined into the published version).
- `9.1.0` — pinned FFmpeg version (submodule tag `n9.1`).

When changing the fixed version, search for `1.0.3-fixed.9.1.0` and update the
root version, `FFmpeg.BINDING_VERSION`, `AvUtil.BINDING_VERSION`, version tests,
`README.md`, `.github/workflows/test.yml` and comments in
`ffmpeg-kmp/build.gradle.kts`.

Maven and npm use the same version string. The release scheme is valid npm
semver, so no suffix rewriting is needed.

## Supported targets

| Platform | Kotlin targets | Packaging |
|---|---|---|
| JVM | `jvm` | per-OS/arch JNI artifacts |
| Android | `android` | AAR with four `jniLibs` ABIs |
| Android Native | `androidNativeArm64`, `androidNativeArm32`, `androidNativeX64`, `androidNativeX86` | cinterop static archive |
| Linux | `linuxX64`, `linuxArm64` | cinterop static archive |
| Windows | `mingwX64` | cinterop static archive |
| macOS | `macosX64`, `macosArm64` | cinterop static archive |
| iOS | `iosX64`, `iosArm64`, `iosSimulatorArm64` | cinterop static archive |
| tvOS | `tvosX64`, `tvosArm64`, `tvosSimulatorArm64` | cinterop static archive |
| watchOS | `watchosX64`, `watchosArm64`, `watchosDeviceArm64`, `watchosSimulatorArm64` | cinterop static archive |
| Kotlin/JS | `js` | embedded Emscripten WebAssembly |
| Kotlin/Wasm | `wasmJs` | embedded Emscripten WebAssembly |

JNI artifacts are `cn.enaium.ffmpeg:ffmpeg-kmp-jni-jvm-<classifier>` for
`linux-x86_64`, `linux-aarch64`, `darwin-x86_64`, `darwin-aarch64` and
`windows-x86_64`. `FFmpegJniLoader` extracts the matching shared library from
the classpath. Android loads the AAR's `jniLibs` by name.

Apple mobile targets cross-compile against the installed Xcode SDKs and publish
one artifact per Kotlin target. Device/simulator tests are link-only.
`watchosArm32` is omitted because current Xcode toolchains no longer support
`armv7k`. Kotlin/Native 2.4.21 exposes no visionOS targets.

macOS builds enable `avfoundation`; Windows builds enable `dshow`. Both come
from FFmpeg itself. FFmpeg is configured with `--disable-autodetect`, so no
optional codec or cryptography libraries (x264, OpenSSL, zlib, …) are linked
and the example only offers LGPL-compatible filters (`hflip`, `vflip`,
`negate`, `gblur`, `hue`, `edgedetect`; GPL-only `boxblur`/`eq` are not
compiled).

Hardware acceleration is explicitly enabled because `--disable-autodetect`
disables the default hardware-acceleration probes:

- macOS, iOS and tvOS: `--enable-videotoolbox`; link `VideoToolbox` and
  `CoreServices` frameworks (watchOS has no VideoToolbox).
- Android and Android Native: `--enable-jni --enable-mediacodec`; link
  `-landroid -lmediandk -ldl`. The Android JVM JNI library registers its
  `JavaVM` with FFmpeg from `JNI_OnLoad`; Android Native has no JVM and uses
  FFmpeg's NDK MediaCodec fallback.
- Windows (MinGW): `--enable-mediafoundation --enable-d3d11va
  --enable-d3d12va --enable-dxva2`; FFmpeg loads D3D/DXGI and MediaFoundation
  DLLs dynamically and links `mfplat`/`mfuuid`. Hardware types are asserted by
  the Windows JVM tests.
- Linux VAAPI is enabled by default on native-architecture Linux builds (host
  arch matches target) when `pkg-config` finds `libva >= 0.35.0` and
  `libva-drm`; pass `-Pffmpeg.vaapi=false` to force software-only artifacts.
  The cinterop def is generated from the final FFmpeg `ffbuild/config.mak`,
  adding `-L<libva libdir>` plus `-lva`/`-lva-drm` only when those components
  were actually enabled. CI installs `pkg-config` and `libva-dev` for the
  Linux test and publish jobs. VAAPI artifacts link the shared libraries, so
  JVM consumers need runtime `libva2`/`libva-drm2` and Kotlin/Native consumers
  need `libva-dev`/`libva-drm` development packages. Cross-compiled
  `linuxArm64` stays software-only unless built on an arm64 Linux host with
  those packages.

Web targets have no hardware acceleration backend.

### Web runtime

`js` and `wasmJs` embed an Emscripten build of FFmpeg (no network, portable C)
in the klib. The runtime and wasm are instantiated synchronously on the first
API call, so the public API is blocking on Node and in the browser. FFmpeg has
no native filesystem in WebAssembly; `libavformat` uses Emscripten MEMFS,
exposed through `FFmpegWeb` in Kotlin and `readFile`/`writeFile`/`deleteFile`/
`exists` in npm.

The npm packages use a separate asynchronous Emscripten build (`MODULARIZE`,
`WASM_ASYNC_COMPILATION`) so browsers do not compile a >8 MB wasm module
synchronously. The browser example loads the npm runtime before the Kotlin/Wasm
module starts; the Kotlin bridge detects the existing `globalThis.__ffmpegWeb`
and skips embedded synchronous initialization. Emscripten and Node are needed
only to build or test web artifacts, not to use the published klib at runtime.

`writeWebExports` includes the shared `fk_error_*` helpers in every per-library
npm package because the JS AVIO callback bridge uses `fk_error_eio()` as its
exception fallback.

## Building

### Submodule and prerequisites

```bash
git submodule update --init --recursive
```

The JVM target requires JDK 22 or newer because `camera-kmp`'s desktop backend
uses the Foreign Function & Memory API. Building native targets needs the
corresponding host toolchains or cross toolchains:

- Android: Android SDK/NDK.
- Linux cross builds: `aarch64-linux-gnu-gcc` / host compiler.
- Windows cross builds: `x86_64-w64-mingw32-gcc` on Linux or macOS; Windows
  hosts run the configure script through MSYS2/Git Bash.
- Apple targets: Xcode SDKs for iPhoneOS, AppleTVOS and WatchOS.
- Web: Emscripten (`emconfigure`, `emmake`, `emcc`) and Node.

### FFmpeg and native build

The FFmpeg build runs its `configure` and `make` for the requested target under
`build/ffmpeg/<target>`. The C shim and JNI library are built by CMake under the
JNI artifact's build directory. Flags used for every target:

```
--disable-programs --disable-doc --disable-debug
--enable-static --disable-shared --enable-pic
--disable-autodetect --disable-asm
--enable-avdevice --enable-avfilter --enable-swscale --enable-swresample
```

`--disable-asm` keeps one portable C code path and removes NASM from the build
requirements. The Apple avfoundation build links IOKit on macOS and the
CoreFoundation/CoreVideo/CoreMedia/AVFoundation/CoreGraphics/Foundation
frameworks on mobile targets.

The WebAssembly build auto-detects a Python 3.10+ interpreter (including the
emsdk-bundled interpreter) and passes it to Emscripten as `EMSDK_PYTHON`. Set
that variable explicitly when several Python installations are present. Every
Emscripten configure and link task needs this environment; if adding a link
task, call the shared Emscripten configuration helper.

### Common commands

```bash
./gradlew jvmTest macosArm64Test
./gradlew jsNodeTest wasmJsNodeTest             # needs Emscripten
./gradlew :ffmpeg-kmp:assembleWasmNpm            # stages npm packages
./gradlew :examples:camera-ffmpeg:wasmJsBrowserDistribution
```

Module checks:

```bash
./gradlew :ffmpeg-kmp:jvmTest :libavutil-kmp:jvmTest
./gradlew :ffmpeg-kmp:wasmJsNodeTest
./gradlew :ffmpeg-kmp:linkDebugTestMacosArm64
```

AVIO bridge checks (round-trip mux/demux through callbacks):

```bash
./gradlew :libavformat-kmp:jvmTest --tests 'cn.enaium.ffmpeg.avformat.AvioContextTest'
./gradlew :libavformat-kmp:macosArm64Test --tests 'cn.enaium.ffmpeg.avformat.AvioContextTest'
./gradlew :libavformat-kmp:jsNodeTest --tests 'cn.enaium.ffmpeg.avformat.AvioContextTest'
./gradlew :libavformat-kmp:wasmJsNodeTest --tests 'cn.enaium.ffmpeg.avformat.AvioContextTest'
```

Apple link checks (one task per target) cover iOS/tvOS/watchOS device and
simulator builds:

```bash
./gradlew :ffmpeg-kmp:linkDebugTestIosArm64 \
  :ffmpeg-kmp:linkDebugTestIosX64 \
  :ffmpeg-kmp:linkDebugTestIosSimulatorArm64 \
  :ffmpeg-kmp:linkDebugTestTvosArm64 \
  :ffmpeg-kmp:linkDebugTestTvosX64 \
  :ffmpeg-kmp:linkDebugTestTvosSimulatorArm64 \
  :ffmpeg-kmp:linkDebugTestWatchosArm64 \
  :ffmpeg-kmp:linkDebugTestWatchosDeviceArm64 \
  :ffmpeg-kmp:linkDebugTestWatchosX64 \
  :ffmpeg-kmp:linkDebugTestWatchosSimulatorArm64
```

### Examples

Run from the repository root:

```bash
# Windowed desktop app
./gradlew :examples:camera-ffmpeg:jvmRun
./gradlew :examples:camera-ffmpeg:runDebugExecutableMacosArm64

# Headless pipeline: 30 synthetic frames, negate + 50% scale + Matroska
./gradlew :examples:camera-ffmpeg:jvmRun \
  --args="--headless --frames=30 --source=synthetic --filter=negate --scale=50 --record --container=matroska"

# Android APK (SDLActivity + native libmain.so)
./gradlew :examples:camera-ffmpeg:android:assembleDebug

# Browser app (SDL3 + ImGui in a canvas)
./gradlew :examples:camera-ffmpeg:wasmJsBrowserDevelopmentRun
./gradlew :examples:camera-ffmpeg:wasmJsBrowserDistribution
python3 -m http.server 8080 \
  --directory examples/camera-ffmpeg/build/dist/wasmJs/productionExecutable
```

The native entry point reads `CAMERA_FFMPEG_*` environment variables. The JVM
entry point accepts the same options as `--frames`, `--source`, `--filter`,
`--scale`, `--record`, `--record-path`, `--container`, etc. Recording files are
written under the process working directory on desktop and under the
app-specific external files directory on Android.

### npm packaging and local publishing

Each library has its own package plus the aggregate package:

- `@enaium/libavutil-kmp` / `initLibavutilKmp()`
- `@enaium/libavcodec-kmp` / `initLibavcodecKmp()`
- `@enaium/libavformat-kmp` / `initLibavformatKmp()`
- `@enaium/libavfilter-kmp` / `initLibavfilterKmp()`
- `@enaium/libswscale-kmp` / `initLibswscaleKmp()`
- `@enaium/libswresample-kmp` / `initLibswresampleKmp()`
- `@enaium/libavdevice-kmp` / `initLibavdeviceKmp()`
- `@enaium/ffmpeg-kmp` / `initFFmpegKmp()` (complete FFmpeg C ABI)

```bash
./gradlew :ffmpeg-kmp:assembleWasmNpm  # stages build/npm/<package-name>
./gradlew :ffmpeg-kmp:publishWasmNpm   # publishes all eight packages
./gradlew :ffmpeg-kmp:publishWasmNpmLibavcodec  # one package
```

`publishWasmNpm` publishes each package separately from a local machine, never
from the CI publish workflow. The token is read from `npm.publish.key` in
`~/.gradle/gradle.properties` or `-Pnpm.publish.key=<token>`. Packages use the
same version as Maven and are published with the `latest` tag.

## CI

Both workflows are manual (`workflow_dispatch`).

- `.github/workflows/test.yml` runs JVM, native, JS/Wasm and Android host tests
  plus the examples on macOS, Linux and Windows. The macOS job also links every
  iOS, tvOS and watchOS test binary and checks Maven Local publication.
- `.github/workflows/publish.yml` publishes every Maven Central artifact from
  the runner that can build it. npm publication is local only.

Maven publishing requires `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`,
`SIGNING_KEY`, `SIGNING_KEY_ID` and `SIGNING_PASSWORD` repository secrets.

The publish workflow uses one job per platform group. If GitHub cancels a
macOS publish job before it starts, rerun the failed job; do not publish npm
until Maven Central propagation is verified.

## Verification notes

### Extended bindings and bridge contracts

- `AvCodecParser.parse` requires an `AvCodecContext`; `fk_parser_parse`
  rejects a null context with `AVERROR(EINVAL)` instead of reaching
  `av_parser_parse2`.
- `fk_graph_segment_link`/`fk_graph_segment_apply` pass real `AVFilterInOut *`
  out-parameters and free them with `avfilter_inout_free`; passing `NULL`
  crashes FFmpeg 9.1.
- FFmpeg 9.1 `sws_getColorspaceDetails`/`sws_setColorspaceDetails` take both
  input and output coefficient tables; the shim preserves the existing tables
  when updating ranges/brightness/contrast/saturation.
- `AvBSFContext.receivePacket` treats both `EAGAIN` and `EOF` as `null`, like
  `AvCodecContext.receivePacket`.
- Passing `null` to `setMetadata` deletes the dictionary entry on all targets.
- `SwrContext.create` frees the native context if `swr_init` fails.
- `fk_swr_*` handles wrap `SwrContext` together with the channel-mapping array
  retained by `swr_set_channel_mapping`; `fk_swr_free` releases both. The map
  length is validated against the `ichl` option and channel indexes are range
  checked.
- `fk_parser_parse` copies parser output before freeing the padded input copy
  (some parsers return pointers into the input) and reports both output size
  and consumed input bytes; `AvCodecParser.parse` returns `AvParserResult`.
- Custom AVIO ops carry a magic tag and atomic active-callback count.
  `fk_avio_free` flushes buffered output, rejects non-custom handles, and
  refuses to free while a callback is active; `AvioContext.close()` throws
  `IllegalStateException` instead of freeing inside a callback.
- Kotlin/Native AVIO callbacks use `StableRef` rather than a global id map,
  and wrap the entire callback body so Kotlin exceptions cannot cross C.

- Use the narrowest Gradle task for the change (module tests, native link task,
  or browser distribution) rather than always running the full CI matrix.
- Native code changes should at least compile and link one native target plus
  JVM.
- FFmpeg version bumps require rebuilding all native/web artifacts; old build
  directories can retain stale archives, so clean affected target directories
  when changing FFmpeg flags or the pinned version.
- Extended binding coverage (buffers, channel layouts, packet side data,
  bitstream filters/parsers, raw/dynamic AVIO, metadata, filter
  templates/segments, swscale colorspace/slices, swresample layouts/delay,
  device enumeration) is exercised by `*ExtensionsTest.kt` across JVM,
  macOS Native, JS Node and Wasm Node.
- P2 coverage (MD5/SHA/SHA512/HMAC/CRC/Adler32/Base64/AES/file mapping,
  hardware contexts, subtitles, programs/chapters/stream groups) lives in
  `AvP2Test`, `AvSubtitleTest` and `AvFormatP2Test`. Platform hardware
  accelerator device implementations are compiled in where the target
  supports them; `AvHardwareTest` checks the corresponding codecs, and
  `AvP2Test.platformHardwareDevice` opens a VideoToolbox device on Apple
  targets.
- Subtitle encoders require `AvCodecContext.subtitleHeader` and
  `timeBase`; the shim stores an owned copy of the header and frees it with
  the context.
- The C hash final functions return the number of digest bytes written so
  WebAssembly bridges can copy the digest through their generic byte helper;
  CRC follows FFmpeg's `av_crc` table semantics (not the usual reflected
  zlib final-XOR form).
- Web changes need `wasmJsNodeTest` and, for UI changes, a real browser check
  against `examples/camera-ffmpeg/build/dist/wasmJs/productionExecutable`.
