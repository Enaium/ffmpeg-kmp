/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avutil

import kotlin.test.Test
import kotlin.test.assertTrue

class AvHardwareJvmTest {
    @Test
    fun expectedDesktopHardwareTypes() {
        val os = System.getProperty("os.name").lowercase()
        val types = AvHWDeviceType.all()
        if (os.contains("mac")) {
            assertTrue(AvHWDeviceType.VIDEOTOOLBOX in types)
        }
        if (os.contains("win")) {
            assertTrue(AvHWDeviceType.D3D11VA in types)
            assertTrue(AvHWDeviceType.D3D12VA in types)
            assertTrue(AvHWDeviceType.DXVA2 in types)
        }
        if (os.contains("linux") && System.getenv("CI") == "true") {
            assertTrue(AvHWDeviceType.VAAPI in types)
        }
    }
}
