package com.mytv.core.datastore

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * PasswordEncryption 功能测试。
 * 验证 AES-128 加解密往返 + 明文不等于密文 + 空字符串边界。
 */
@RunWith(AndroidJUnit4::class)
class PasswordEncryptionTest {

    @Test
    fun encryptDecryptRoundTrip() {
        val plain = "mySecretPassword123!"
        val encrypted = PasswordEncryption.encrypt(plain)
        val decrypted = PasswordEncryption.decrypt(encrypted)

        assertEquals(plain, decrypted)
    }

    @Test
    fun encryptedTextDiffersFromPlain() {
        val plain = "password"
        val encrypted = PasswordEncryption.encrypt(plain)

        assertNotEquals(plain, encrypted)
    }

    @Test
    fun emptyStringReturnsEmpty() {
        assertEquals("", PasswordEncryption.encrypt(""))
        assertEquals("", PasswordEncryption.decrypt(""))
    }

    @Test
    fun chinesePassword() {
        val plain = "中文密码测试"
        val encrypted = PasswordEncryption.encrypt(plain)
        val decrypted = PasswordEncryption.decrypt(encrypted)

        assertEquals(plain, decrypted)
    }

    @Test
    fun decryptPlainFallback() {
        // 旧的明文数据应直接返回（不崩溃）
        val plain = "oldPlaintextPassword"
        assertEquals(plain, PasswordEncryption.decrypt(plain))
    }

    @Test
    fun newCiphertextUsesV2Prefix() {
        val encrypted = PasswordEncryption.encrypt("password")
        assertEquals(true, encrypted.startsWith("v2:"))
    }

    @Test
    fun samePlaintextProducesDifferentCiphertext() {
        val first = PasswordEncryption.encrypt("same-password")
        val second = PasswordEncryption.encrypt("same-password")
        assertNotEquals(first, second)
        assertEquals("same-password", PasswordEncryption.decrypt(first))
        assertEquals("same-password", PasswordEncryption.decrypt(second))
    }
}
