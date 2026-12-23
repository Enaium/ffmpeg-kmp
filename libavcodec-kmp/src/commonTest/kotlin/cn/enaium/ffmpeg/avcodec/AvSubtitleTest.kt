/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avcodec

import cn.enaium.ffmpeg.avutil.AvException
import cn.enaium.ffmpeg.avutil.AvRational
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AvSubtitleTest {
    @Test
    fun decodeAndEncodeSubRip() {
        val input = "1\n00:00:00,000 --> 00:00:01,000\nHello\n".encodeToByteArray()
        AvCodecContext.create(AvCodec.decoder("subrip")).use { decoder ->
            decoder.open()
            AvPacket.create().use { packet ->
                packet.setData(input)
                val subtitle = decoder.decodeSubtitle(packet)
                assertNotNull(subtitle)
                subtitle.use {
                    assertTrue(it.rectCount >= 1)
                    val rect = it.rect(0)
                    assertEquals(AvSubtitleType.ASS, rect.type)
                    assertTrue(rect.ass?.contains("Hello") == true)
                    assertTrue(it.rects.isNotEmpty())
                }
            }
        }

        AvCodecContext.create(AvCodec.encoder("subrip")).use { encoder ->
            encoder.timeBase = AvRational(1, 1000)
            encoder.subtitleHeader = DEFAULT_ASS_HEADER.encodeToByteArray()
            assertEquals(DEFAULT_ASS_HEADER, encoder.subtitleHeader?.decodeToString())
            encoder.open()
            AvSubtitle.create().use { subtitle ->
                subtitle.format = 1
                subtitle.startDisplayTime = 0
                subtitle.endDisplayTime = 1000
                val index = subtitle.addRect(AvSubtitleType.ASS)
                subtitle.setRectAss(index, "0,0,Default,,0,0,0,,Hello")
                val encoded = subtitle.encode(encoder)
                assertTrue(encoded.isNotEmpty())
                assertTrue(encoded.decodeToString().contains("Hello"))
            }
        }
    }

    private companion object {
        val DEFAULT_ASS_HEADER = """
            [Script Info]
            ScriptType: v4.00+
            PlayResX: 384
            PlayResY: 288
            ScaledBorderAndShadow: yes

            [V4+ Styles]
            Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
            Style: Default,Arial,16,&Hffffff,&Hffffff,&H0,&H0,0,0,0,0,100,100,0,0,1,1,0,2,10,10,10,1

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
        """.trimIndent() + "\n"
    }

    @Test
    fun clearsSubtitleRectData() {
        AvSubtitle.create().use { subtitle ->
            val index = subtitle.addRect(
                type = AvSubtitleType.TEXT,
                x = 1,
                y = 2,
                w = 3,
                h = 4,
            )
            assertEquals(1, subtitle.rectCount)
            subtitle.setRectText(index, "hello")
            assertEquals("hello", subtitle.rect(index).text)
            subtitle.setRectAss(index, "ass")
            assertEquals("ass", subtitle.rect(index).ass)
            subtitle.setRectText(index, null)
            subtitle.setRectAss(index, null)
            assertNull(subtitle.rect(index).text)
            assertNull(subtitle.rect(index).ass)
            subtitle.clear()
            assertEquals(0, subtitle.rectCount)
            assertFailsWith<AvException> { subtitle.setRectText(0, "gone") }
        }
    }
}
