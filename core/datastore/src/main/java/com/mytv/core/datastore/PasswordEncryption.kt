package com.mytv.core.datastore

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * OpenList 密码本地加密。
 *
 * 新数据使用 Android Keystore 中不可导出的 AES/GCM 密钥。
 * 仍能读取旧版硬编码 AES/ECB 密文和历史明文，读取成功后由 Store 立刻重写为新格式。
 * 加密失败不会回退成明文。
 */
internal object PasswordEncryption {
    private const val PREFIX_V2 = "v2:"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "mytv_openlist_password"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    private const val LEGACY_ALGORITHM = "AES"
    private val legacyKey = SecretKeySpec(
        byteArrayOf(
            77, 121, 84, 86, 50, 48, 50, 52, 83, 101, 99, 114, 101, 116, 75, 121,
        ),
        LEGACY_ALGORITHM,
    )

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        require(iv.size == GCM_IV_BYTES) { "unexpected GCM IV size" }
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, payload, 0, iv.size)
        System.arraycopy(encrypted, 0, payload, iv.size, encrypted.size)
        return PREFIX_V2 + Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty()) return ""
        if (stored.startsWith(PREFIX_V2)) {
            return decryptV2(stored.removePrefix(PREFIX_V2))
        }
        return decryptLegacyOrPlain(stored)
    }

    fun needsReencrypt(stored: String): Boolean =
        stored.isNotEmpty() && !stored.startsWith(PREFIX_V2)

    private fun decryptV2(payloadB64: String): String {
        val payload = Base64.decode(payloadB64, Base64.NO_WRAP)
        if (payload.size <= GCM_IV_BYTES) return ""
        val iv = payload.copyOfRange(0, GCM_IV_BYTES)
        val cipherText = payload.copyOfRange(GCM_IV_BYTES, payload.size)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    private fun decryptLegacyOrPlain(stored: String): String = try {
        val cipher = Cipher.getInstance(LEGACY_ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, legacyKey)
        String(cipher.doFinal(Base64.decode(stored, Base64.NO_WRAP)), Charsets.UTF_8)
    } catch (_: Exception) {
        stored
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
