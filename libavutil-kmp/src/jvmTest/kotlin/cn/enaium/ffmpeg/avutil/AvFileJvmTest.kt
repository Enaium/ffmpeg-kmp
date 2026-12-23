/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avutil

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AvFileJvmTest {
    @Test
    fun mapsFilesOnJvm() {
        val file = File.createTempFile("ffmpeg-kmp-avfile-", ".bin")
        try {
            val payload = "ffmpeg-kmp-file-map".encodeToByteArray()
            file.writeBytes(payload)
            AvFile.map(file.absolutePath).use { mapping ->
                assertEquals(payload.size, mapping.size)
                assertContentEquals(payload, mapping.read())
                val out = ByteArray(payload.size)
                assertEquals(payload.size, mapping.copyTo(out))
                assertContentEquals(payload, out)
            }
        } finally {
            file.delete()
        }

        val empty = File.createTempFile("ffmpeg-kmp-avfile-empty-", ".bin")
        try {
            empty.writeBytes(ByteArray(0))
            AvFile.map(empty.absolutePath).use { mapping ->
                assertEquals(0, mapping.size)
                assertTrue(mapping.read().isEmpty())
            }
        } finally {
            empty.delete()
        }
    }
}
