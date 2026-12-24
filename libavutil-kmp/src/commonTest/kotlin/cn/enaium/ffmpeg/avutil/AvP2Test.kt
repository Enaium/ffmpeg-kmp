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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AvP2Test {
    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { it.toUByte().toString(16).padStart(2, '0') }

    @Test
    fun hashes() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", hex(AvMD5.digest(ByteArray(0))))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", hex(AvMD5.digest("abc".encodeToByteArray())))

        assertEquals(
            "a9993e364706816aba3e25717850c26c9cd0d89d",
            hex(AvSHA.digest("abc".encodeToByteArray(), 160)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            hex(AvSHA.digest("abc".encodeToByteArray(), 256)),
        )
        assertEquals(
            "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a" +
                "2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f",
            hex(AvSHA512.digest("abc".encodeToByteArray())),
        )
        assertEquals(20, AvSHA.digest(ByteArray(0), 160).size)
        assertEquals(28, AvSHA.digest(ByteArray(0), 224).size)
        assertEquals(32, AvSHA.digest(ByteArray(0), 256).size)
        assertEquals(28, AvSHA512.digest(ByteArray(0), 224).size)
        assertEquals(48, AvSHA512.digest(ByteArray(0), 384).size)
        assertEquals(64, AvSHA512.digest(ByteArray(0), 512).size)

        assertEquals(
            "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8",
            hex(
                AvHMAC.compute(
                    AvHMACType.SHA256,
                    "key".encodeToByteArray(),
                    "The quick brown fox jumps over the lazy dog".encodeToByteArray(),
                ),
            ),
        )
    }

    @Test
    fun checksumsAndBase64() {
        val data = "123456789".encodeToByteArray()
        assertEquals(0x7F89A189, AvCRC.calculate(AvCRC.CRC_32_IEEE, data))
        assertEquals(0x11E60398.toInt(), AvAdler32.compute("Wikipedia".encodeToByteArray()))

        val encoded = AvBase64.encode("hello world".encodeToByteArray())
        assertEquals("aGVsbG8gd29ybGQ=", encoded)
        assertContentEquals("hello world".encodeToByteArray(), AvBase64.decode(encoded))
        assertContentEquals(ByteArray(0), AvBase64.decode(AvBase64.encode(ByteArray(0))))
    }

    @Test
    fun aesEcbVector() {
        val key = ByteArray(16) { it.toByte() }
        val plain = ByteArray(16) { (it * 0x11).toByte() }
        val expected = hexToBytes("69c4e0d86a7b0430d8cdb78070b4c55a")
        AvAES.create().use { aes ->
            aes.init(key, 128, decrypt = false)
            assertContentEquals(expected, aes.crypt(plain))
        }
        AvAES.create().use { aes ->
            aes.init(key, 128, decrypt = true)
            assertContentEquals(plain, aes.crypt(expected))
        }
    }

    @Test
    fun aesCbcVectorAndIvUpdate() {
        val key = hexToBytes("2b7e151628aed2a6abf7158809cf4f3c")
        val iv = hexToBytes("000102030405060708090a0b0c0d0e0f")
        val plain = hexToBytes("6bc1bee22e409f96e93d7e117393172a")
        val expected = hexToBytes("7649abac8119b246cee98e9b12e9197d")
        AvAES.create().use { aes ->
            aes.init(key, 128, decrypt = false)
            assertContentEquals(expected, aes.crypt(plain, iv.copyOf()))
            val mutatingIv = iv.copyOf()
            assertContentEquals(expected, aes.crypt(plain, mutatingIv))
            assertContentEquals(expected, mutatingIv)
        }
        AvAES.create().use { aes ->
            aes.init(key, 128, decrypt = true)
            assertContentEquals(plain, aes.crypt(expected, iv.copyOf()))
        }
    }

    @Test
    fun hardwareTypesAndErrors() {
        assertEquals(AvHWDeviceType.VIDEOTOOLBOX, AvHWDeviceType.find("videotoolbox"))
        assertEquals("cuda", AvHWDeviceType.name(AvHWDeviceType.CUDA))
        assertNull(AvHWDeviceType.find("not-a-device"))
        assertTrue(AvHWDeviceType.all().all { AvHWDeviceType.name(it) != null })
        assertFailsWith<AvException> { AvHWDeviceContext.allocate(AvHWDeviceType.NONE) }
        assertFailsWith<AvException> { AvFile.map("ffmpeg-kmp-missing-file") }
    }

    @Test
    fun platformHardwareDevice() {
        if (AvHWDeviceType.VIDEOTOOLBOX in AvHWDeviceType.all()) {
            AvHWDeviceContext.create(AvHWDeviceType.VIDEOTOOLBOX).use { context ->
                assertEquals(AvHWDeviceType.VIDEOTOOLBOX, context.type)
            }
        }
    }

    private fun hexToBytes(value: String): ByteArray =
        ByteArray(value.length / 2) { index ->
            value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
}
