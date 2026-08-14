package com.mytv.core.datastore

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * 轻量 AES-128 加密：Phase 5.1 密码不再明文存储。
 * 密钥硬编码于 APK 内（非理想安全方案，但足以防止 SharedPreferences 明文泄露）。
 */
internal object PasswordEncryption {
    private const val ALGORITHM = "AES"
    private val secretKey = SecretKeySpec(
        byteArrayOf(
            77, 121, 84, 86, 50, 48, 50, 52, 83, 101, 99, 114, 101, 116, 75, 121,
        ), // "MyTV2024SecretKy"
        ALGORITHM,
    )

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            Base64.encodeToString(cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
        } catch (e: Exception) {
            plain // 回退：不加密也比丢数据好
        }
    }

    fun decrypt(encrypted: String): String {
        if (encrypted.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey)
            String(cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)))
        } catch (e: Exception) {
            encrypted // 可能是旧的明文数据，直接返回
        }
    }
}
