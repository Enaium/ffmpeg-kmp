/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avformat

import cn.enaium.ffmpeg.avcodec.AvCodec
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AvFormatP2Test {
    @Test
    fun programsAndStreamGroups() {
        val filename = "ffmpeg-kmp-test-p2-${Random.nextInt(Int.MAX_VALUE)}.mkv"
        AvFormatContext.createOutput("matroska", filename).use { context ->
            val stream = context.newStream(AvCodec.encoder("mpeg4"))

            val program = context.newProgram(7)
            assertEquals(7, program.id)
            context.addProgramStreamIndex(7, stream.index)
            assertEquals(listOf(stream.index), program.streamIndexes)
            assertEquals(7, context.findProgramFromStream(stream.index)?.id)

            program.setMetadata("service_name", "Demo")
            assertEquals("Demo", program.metadata("service_name"))
            assertEquals("Demo", program.metadata()["service_name"])
            program.setMetadata("service_name", null)
            assertEquals(null, program.metadata("service_name"))
            assertTrue(context.programs.isNotEmpty())

            val group = context.newStreamGroup(AvStreamGroupParamsType.TILE_GRID)
            group.id = 11
            group.disposition = 1
            group.addStream(stream)
            val child = context.newStreamGroup(AvStreamGroupParamsType.TREF)
            child.addStream(stream)
            group.addStreamGroup(child)
            assertEquals(11, group.id)
            assertEquals(AvStreamGroupParamsType.TILE_GRID, group.type)
            assertEquals(2, group.nbEntries)
            assertEquals(listOf(AvStreamGroupEntryType.STREAM, AvStreamGroupEntryType.STREAM_GROUP), group.entries.map { it.type })
            assertEquals(stream.index, group.entries[0].streamIndex)
            assertEquals(child.index, group.entries[1].groupIndex)
            group.setMetadata("name", "tiles")
            assertEquals("tiles", group.metadata("name"))
            assertEquals("Tile Grid", AvStreamGroup.name(group.type))
            assertTrue(context.streamGroups.isNotEmpty())
            assertTrue(context.chapters.isEmpty())
        }
    }
}
