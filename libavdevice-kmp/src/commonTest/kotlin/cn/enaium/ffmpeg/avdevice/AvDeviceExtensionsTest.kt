/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avdevice

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AvDeviceExtensionsTest {
    @Test
    fun deviceMetadataAndLavfiDiscovery() {
        assertTrue(AvDevice.version > 0)
        assertTrue(AvDevice.configuration?.isNotEmpty() == true)
        assertTrue(AvDevice.license?.isNotEmpty() == true)
        assertNotNull(AvDevice.findInputFormat("lavfi"))
    }
}
