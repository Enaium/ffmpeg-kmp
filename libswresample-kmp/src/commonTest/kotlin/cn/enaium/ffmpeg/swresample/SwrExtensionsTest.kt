/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.swresample

import cn.enaium.ffmpeg.avutil.AvChannelLayout
import cn.enaium.ffmpeg.avutil.AvFrame
import cn.enaium.ffmpeg.avutil.AvSampleFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwrExtensionsTest {
    @Test
    fun layoutsRawConvertAndDelay() {
        AvChannelLayout.default(2).use { inputLayout ->
            AvChannelLayout.default(2).use { outputLayout ->
                SwrContext.create(
                    inputLayout = inputLayout,
                    inputFormat = AvSampleFormat.S16,
                    inputSampleRate = 44_100,
                    outputLayout = outputLayout,
                    outputFormat = AvSampleFormat.FLTP,
                    outputSampleRate = 48_000,
                ).use { resampler ->
                    assertTrue(resampler.isInitialized)
                    assertEquals(44_100, resampler.inputSampleRate)
                    assertEquals(2, resampler.inputChannels)

                    AvFrame.audio(44_100, AvSampleFormat.S16, 1024, 2).use { input ->
                        input.writePlane(0, ByteArray(input.planeSize(0)))
                        val outSamples = resampler.outSamples(1024)
                        AvFrame.audio(48_000, AvSampleFormat.FLTP, outSamples, 2).use { output ->
                            val converted = resampler.convertRaw(output, input)
                            assertTrue(converted > 0)
                            assertTrue(converted <= outSamples)
                        }
                    }
                    assertTrue(resampler.delay(48_000) >= 0)
                }
            }
        }
    }

    @Test
    fun channelMappingBeforeInit() {
        AvChannelLayout.default(2).use { inputLayout ->
            AvChannelLayout.default(2).use { outputLayout ->
                SwrContext.create(
                    inputLayout = inputLayout,
                    inputFormat = AvSampleFormat.S16,
                    inputSampleRate = 48_000,
                    outputLayout = outputLayout,
                    outputFormat = AvSampleFormat.S16,
                    outputSampleRate = 48_000,
                    initialize = false,
                ).use { resampler ->
                    assertFalse(resampler.isInitialized)
                    resampler.setChannelMapping(intArrayOf(0, 1))
                    resampler.init()
                    assertTrue(resampler.isInitialized)
                }
            }
        }
    }

    @Test
    fun planarTenChannelRawConversion() {
        AvChannelLayout.default(10).use { inputLayout ->
            AvChannelLayout.default(10).use { outputLayout ->
                SwrContext.create(
                    inputLayout = inputLayout,
                    inputFormat = AvSampleFormat.S16,
                    inputSampleRate = 48_000,
                    outputLayout = outputLayout,
                    outputFormat = AvSampleFormat.S16P,
                    outputSampleRate = 48_000,
                ).use { resampler ->
                    AvFrame.audio(48_000, AvSampleFormat.S16, 64, 10).use { input ->
                        input.writePlane(0, ByteArray(input.planeSize(0)))
                        AvFrame.audio(48_000, AvSampleFormat.S16P, 64, 10).use { output ->
                            assertTrue(output.planeSize(9) > 0)
                            assertEquals(output.planeSize(9), output.copyPlane(9).size)
                            assertEquals(64, resampler.convertRaw(output, input))
                        }
                    }
                }
            }
        }
    }
}
