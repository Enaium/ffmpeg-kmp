/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avcodec

import cn.enaium.ffmpeg.avutil.AvHWDeviceType
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AvHardwareTest {
    @Test
    fun hardwareCodecsFollowCompiledDeviceTypes() {
        val types = AvHWDeviceType.all()
        if (AvHWDeviceType.VIDEOTOOLBOX in types) {
            assertNotNull(AvCodec.encoder("h264_videotoolbox"))
            assertNotNull(AvCodec.decoder("hevc"))
        }
        if (AvHWDeviceType.MEDIACODEC in types) {
            assertNotNull(AvCodec.decoder("h264_mediacodec"))
            assertNotNull(AvCodec.encoder("h264_mediacodec"))
        }
        if (AvHWDeviceType.VAAPI in types) {
            assertNotNull(AvCodec.encoder("h264_vaapi"))
            assertNotNull(AvCodec.decoder("h264"))
        }
        if (AvHWDeviceType.D3D11VA in types ||
            AvHWDeviceType.D3D12VA in types ||
            AvHWDeviceType.DXVA2 in types
        ) {
            assertTrue(AvHWDeviceType.D3D11VA in types)
            assertTrue(AvHWDeviceType.D3D12VA in types)
            assertTrue(AvHWDeviceType.DXVA2 in types)
            assertNotNull(AvCodec.decoder("h264"))
        }
    }
}
