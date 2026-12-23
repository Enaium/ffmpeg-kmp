/*
 * Copyright (c) 2026 Enaium
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 */

package cn.enaium.ffmpeg.avutil

import cn.enaium.ffmpeg.native.FFmpegNative

/** Incremental MD5 hashing (`av_md5_*`). */
public class AvMD5 private constructor() : AutoCloseable {
    private var handle: Long = FFmpegNative.md5Alloc().also {
        if (it == 0L) throw AvException("av_md5_alloc failed")
        FFmpegNative.md5Init(it)
    }

    public fun update(data: ByteArray) {
        check(handle != 0L) { "AvMD5 is closed" }
        FFmpegNative.md5Update(handle, data)
    }

    public fun final(): ByteArray {
        check(handle != 0L) { "AvMD5 is closed" }
        val out = ByteArray(16)
        FFmpegNative.md5Final(handle, out)
        return out
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.md5Free(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(): AvMD5 = AvMD5()

        public fun digest(data: ByteArray): ByteArray =
            create().use { it.update(data); it.final() }
    }
}

/** Incremental SHA-1/SHA-2 hashing (`av_sha_*`). [bits] is 160, 224 or 256. */
public class AvSHA private constructor(public val bits: Int) : AutoCloseable {
    private var handle: Long = FFmpegNative.shaAlloc()
    public val digestSize: Int = bits / 8

    init {
        if (handle == 0L) throw AvException("av_sha_alloc failed")
        val result = FFmpegNative.shaInit(handle, bits)
        if (result < 0) {
            close()
            throw AvException("av_sha_init($bits) failed", result)
        }
    }

    public fun update(data: ByteArray) {
        check(handle != 0L) { "AvSHA is closed" }
        FFmpegNative.shaUpdate(handle, data)
    }

    public fun final(): ByteArray {
        check(handle != 0L) { "AvSHA is closed" }
        val out = ByteArray(32)
        FFmpegNative.shaFinal(handle, out)
        return out.copyOf(digestSize)
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.shaFree(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(bits: Int = 256): AvSHA {
            require(bits == 160 || bits == 224 || bits == 256) { "Unsupported SHA bits: $bits" }
            return AvSHA(bits)
        }

        public fun digest(data: ByteArray, bits: Int = 256): ByteArray =
            create(bits).use { it.update(data); it.final() }
    }
}

/** Incremental SHA-512 family hashing (`av_sha512_*`). [bits] is 224/256/384/512. */
public class AvSHA512 private constructor(public val bits: Int) : AutoCloseable {
    private var handle: Long = FFmpegNative.sha512Alloc()
    public val digestSize: Int = bits / 8

    init {
        if (handle == 0L) throw AvException("av_sha512_alloc failed")
        val result = FFmpegNative.sha512Init(handle, bits)
        if (result < 0) {
            close()
            throw AvException("av_sha512_init($bits) failed", result)
        }
    }

    public fun update(data: ByteArray) {
        check(handle != 0L) { "AvSHA512 is closed" }
        FFmpegNative.sha512Update(handle, data)
    }

    public fun final(): ByteArray {
        check(handle != 0L) { "AvSHA512 is closed" }
        val out = ByteArray(64)
        FFmpegNative.sha512Final(handle, out)
        return out.copyOf(digestSize)
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.sha512Free(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(bits: Int = 512): AvSHA512 {
            require(bits == 224 || bits == 256 || bits == 384 || bits == 512) {
                "Unsupported SHA-512 bits: $bits"
            }
            return AvSHA512(bits)
        }

        public fun digest(data: ByteArray, bits: Int = 512): ByteArray =
            create(bits).use { it.update(data); it.final() }
    }
}

/** `AVHMACType` values. */
public object AvHMACType {
    public const val MD5: Int = 0
    public const val SHA1: Int = 1
    public const val SHA224: Int = 2
    public const val SHA256: Int = 3
    public const val SHA384: Int = 4
    public const val SHA512: Int = 5
}

/** Incremental HMAC hashing (`av_hmac_*`). */
public class AvHMAC private constructor(public val type: Int) : AutoCloseable {
    private var handle: Long = FFmpegNative.hmacAlloc(type)
    public val digestSize: Int = when (type) {
        AvHMACType.MD5 -> 16
        AvHMACType.SHA1 -> 20
        AvHMACType.SHA224 -> 28
        AvHMACType.SHA256 -> 32
        AvHMACType.SHA384 -> 48
        AvHMACType.SHA512 -> 64
        else -> throw IllegalArgumentException("Unsupported HMAC type: $type")
    }

    init {
        if (handle == 0L) throw AvException("av_hmac_alloc($type) failed")
    }

    public fun init(key: ByteArray) {
        check(handle != 0L) { "AvHMAC is closed" }
        FFmpegNative.hmacInit(handle, key)
    }

    public fun update(data: ByteArray) {
        check(handle != 0L) { "AvHMAC is closed" }
        FFmpegNative.hmacUpdate(handle, data)
    }

    public fun final(): ByteArray {
        check(handle != 0L) { "AvHMAC is closed" }
        val out = ByteArray(digestSize)
        val written = FFmpegNative.hmacFinal(handle, out)
        if (written < 0) throw AvException("av_hmac_final failed", written)
        return out.copyOf(written)
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.hmacFree(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(type: Int): AvHMAC {
            require(type in AvHMACType.MD5..AvHMACType.SHA512) { "Unsupported HMAC type: $type" }
            return AvHMAC(type)
        }

        public fun compute(type: Int, key: ByteArray, data: ByteArray): ByteArray =
            create(type).use { it.init(key); it.update(data); it.final() }
    }
}

/** Standard CRC identifiers (`AVCRCId`) and calculations (`av_crc_*`). */
public object AvCRC {
    public const val CRC_8_ATM: Int = 0
    public const val CRC_16_ANSI: Int = 1
    public const val CRC_16_CCITT: Int = 2
    public const val CRC_32_IEEE: Int = 3
    public const val CRC_32_IEEE_LE: Int = 4
    public const val CRC_16_ANSI_LE: Int = 5
    public const val CRC_24_IEEE: Int = 6
    public const val CRC_8_EBU: Int = 7

    public fun calculate(id: Int, data: ByteArray, initial: Int = 0): Int {
        require(id in CRC_8_ATM..CRC_8_EBU) { "Unknown CRC id: $id" }
        return FFmpegNative.crcCalc(id, initial, data)
    }

    /** `av_crc_init` + `av_crc` for a custom polynomial. */
    public fun calculateCustom(
        data: ByteArray,
        le: Boolean,
        bits: Int,
        poly: Int,
        initial: Int = 0,
    ): Int {
        require(bits in 1..32) { "CRC bits must be in 1..32" }
        return FFmpegNative.crcCalcCustom(if (le) 1 else 0, bits, poly, initial, data)
    }
}

/** Adler-32 checksum (`av_adler32_update`). */
public object AvAdler32 {
    public const val INITIAL: Int = 1

    public fun update(adler: Int, data: ByteArray): Int =
        FFmpegNative.adler32Update(adler, data)

    public fun compute(data: ByteArray): Int = update(INITIAL, data)
}

/** Base64 encoding/decoding (`av_base64_encode` / `av_base64_decode`). */
public object AvBase64 {
    public fun encode(data: ByteArray): String {
        val capacity = ((data.size + 2) / 3) * 4 + 1
        val out = ByteArray(capacity)
        val written = FFmpegNative.base64Encode(data, out)
        if (written < 0) throw AvException("av_base64_encode failed", written)
        return out.decodeToString(0, written)
    }

    public fun decode(value: String): ByteArray {
        val capacity = maxOf(1, ((value.length + 3) / 4) * 3 + 4)
        val out = ByteArray(capacity)
        val written = FFmpegNative.base64Decode(value, out)
        if (written < 0) throw AvException("av_base64_decode failed", written)
        return out.copyOf(written)
    }
}

/**
 * AES block cipher (`av_aes_*`). Call [init] before [crypt]. With an IV this
 * uses CBC and advances the supplied IV buffer; without an IV it is ECB.
 */
public class AvAES private constructor() : AutoCloseable {
    private var handle: Long = FFmpegNative.aesAlloc().also {
        if (it == 0L) throw AvException("av_aes_alloc failed")
    }

    public fun init(key: ByteArray, keyBits: Int = key.size * 8, decrypt: Boolean = false) {
        check(handle != 0L) { "AvAES is closed" }
        require(keyBits == 128 || keyBits == 192 || keyBits == 256) {
            "AES keyBits must be 128, 192 or 256"
        }
        require(key.size == keyBits / 8) { "AES key must be ${keyBits / 8} bytes" }
        val result = FFmpegNative.aesInit(handle, key, keyBits, decrypt)
        if (result < 0) throw AvException("av_aes_init failed", result)
    }

    public fun crypt(data: ByteArray, iv: ByteArray? = null): ByteArray {
        check(handle != 0L) { "AvAES is closed" }
        require(data.size % 16 == 0) { "AES data size must be a multiple of 16" }
        require(iv == null || iv.size == 16) { "AES IV must be 16 bytes" }
        val out = data.copyOf()
        val result = FFmpegNative.aesCrypt(handle, out, iv)
        if (result < 0) throw AvException("av_aes_crypt failed", result)
        return out
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.aesFree(handle)
            handle = 0L
        }
    }

    public companion object {
        public fun create(): AvAES = AvAES()
    }
}

/** A read-only mapped file returned by [AvFile.map]. */
public class AvFileMapping internal constructor(private var handle: Long) : AutoCloseable {
    public val size: Int = FFmpegNative.fileMapSize(handle)

    public fun read(): ByteArray {
        check(handle != 0L) { "AvFileMapping is closed" }
        val out = ByteArray(size)
        val copied = FFmpegNative.fileMapCopy(handle, out)
        if (copied < 0) throw AvException("av_file_map copy failed", copied)
        return if (copied == size) out else out.copyOf(copied)
    }

    public fun copyTo(out: ByteArray): Int {
        check(handle != 0L) { "AvFileMapping is closed" }
        val copied = FFmpegNative.fileMapCopy(handle, out)
        if (copied < 0) throw AvException("av_file_map copy failed", copied)
        return copied
    }

    override fun close() {
        if (handle != 0L) {
            FFmpegNative.fileMapClose(handle)
            handle = 0L
        }
    }
}

/** File mapping helpers (`av_file_map` / `av_file_unmap`). */
public object AvFile {
    public fun map(path: String): AvFileMapping {
        val handle = FFmpegNative.fileMap(path)
        if (handle == 0L) {
            throw AvException("av_file_map('$path') failed", FFmpegNative.lastError())
        }
        return AvFileMapping(handle)
    }
}
