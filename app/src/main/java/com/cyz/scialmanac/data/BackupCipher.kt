package com.cyz.scialmanac.data

import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal class PasswordRequired : Exception()

// File layout: authenticated version marker, random salt, nonce, ciphertext with GCM tag.
internal object BackupCipher {
    private val marker = "SciAlmanac:3\n".encodeToByteArray()
    private val random = SecureRandom()
    private const val LIMIT = 32 * 1024 * 1024

    fun matches(input: BufferedInputStream): Boolean {
        input.mark(marker.size + 1)
        val matches = input.readNBytes(marker.size).contentEquals(marker)
        if (!matches) input.reset()
        return matches
    }

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, nonce: ByteArray): Cipher {
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        val raw = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(raw, "AES"), GCMParameterSpec(128, nonce))
                updateAAD(marker)
            }
        } finally {
            raw.fill(0)
        }
    }

    fun write(data: ByteArray, password: CharArray, out: OutputStream) {
        val salt = ByteArray(16).also(random::nextBytes)
        val nonce = ByteArray(12).also(random::nextBytes)
        val encrypted = try {
            require(data.size <= LIMIT) { "备份内容超过 32 MB" }
            cipher(Cipher.ENCRYPT_MODE, password, salt, nonce).doFinal(data)
        } finally {
            data.fill(0)
        }
        out.write(marker)
        out.write(salt)
        out.write(nonce)
        out.write(encrypted)
    }

    fun read(input: InputStream, password: CharArray): ByteArray {
        val salt = input.readNBytes(16)
        val nonce = input.readNBytes(12)
        val encrypted = input.readNBytes(LIMIT + 17)
        require(encrypted.size in 16..(LIMIT + 16)) { "备份大小异常或文件不完整" }
        return try {
            cipher(Cipher.DECRYPT_MODE, password, salt, nonce).doFinal(encrypted)
        } catch (_: GeneralSecurityException) {
            error("备份密码错误或文件损坏")
        }
    }
}
