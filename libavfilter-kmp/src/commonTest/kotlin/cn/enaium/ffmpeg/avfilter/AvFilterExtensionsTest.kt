/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avfilter

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AvFilterExtensionsTest {
    @Test
    fun filterEnumerationAndParsing() {
        assertNotNull(AvFilter.find("negate"))
        assertTrue(AvFilter.all().any { it.name == "negate" })

        AvFilterGraph.create().use { graph ->
            graph.parse("color@src=c=red:s=32x32:r=1[out];[out]buffersink@sink")
            graph.configure()
            val sink = graph.getFilter("buffersink@sink")
            assertNotNull(sink)
            val frame = graph.getFrame(sink)
            assertNotNull(frame)
            frame.use {
                assertEquals(32, it.width)
                assertEquals(32, it.height)
            }
            assertTrue(graph.dump().isNotEmpty())
        }
    }

    @Test
    fun segmentApiAndSinkProperties() {
        AvFilterGraph.create().use { graph ->
            graph.createSegment("color@src=c=blue:s=16x16:r=25[out];[out]buffersink@sink").use { segment ->
                segment.createFilters()
                segment.applyOptions()
                segment.init()
                segment.link()
                segment.apply()
            }
            graph.configure()
            val sink = graph.getFilter("buffersink@sink")
            assertNotNull(sink)
            graph.getFrame(sink)?.use {
                assertEquals(16, it.width)
                assertEquals(16, it.height)
            }
        }

        AvFilterGraph.create().use { graph ->
            val source = graph.createFilter("color", "src", "c=red:s=32x24:r=1")
            val sink = graph.createFilter("buffersink", "sink")
            graph.link(source, 0, sink, 0)
            graph.configure()
            assertEquals(0, graph.sinkMediaType(sink))
            assertEquals(32, graph.sinkWidth(sink))
            assertEquals(24, graph.sinkHeight(sink))
            assertEquals(1, graph.sinkFrameRate(sink).numerator)
            assertTrue(graph.sinkTimeBase(sink).denominator > 0)
            graph.getFrame(sink, AvBuffersinkFlag.PEEK)?.use {
                assertEquals(32, it.width)
            }
            graph.getFrame(sink)?.use {
                assertEquals(24, it.height)
            }
        }
    }
}
