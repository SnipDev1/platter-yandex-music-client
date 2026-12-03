package com.platter.music.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and stores the Yandex OAuth token and Platter Stats JWT in private
 * SharedPreferences using Android KeyStore AES-GCM.
 */
class SecureTokenStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedStatsJwt: String? = null

    @Volatile
    private var cachedStatsUid: Long = 0L

    fun saveToken(token: String) {
        val trimmed = token.trim()
        require(trimmed.isNotEmpty()) { "Token cannot be empty" }
        val encoded = encryptString(trimmed)
        prefs.edit().putString(KEY_TOKEN_ENC, encoded).apply()
        cachedToken = trimmed
    }

    fun getToken(): String? {
        cachedToken?.let { return it }
        val encoded = prefs.getString(KEY_TOKEN_ENC, null) ?: return null
        return decryptString(encoded)?.also { cachedToken = it }
    }

    fun clearToken() {
        cachedToken = null
        prefs.edit().remove(KEY_TOKEN_ENC).apply()
        clearStatsSession()
    }

    fun saveStatsSession(uid: Long, jwt: String) {
        val trimmed = jwt.trim()
        if (uid <= 0L || trimmed.isEmpty()) return
        val encoded = encryptString(trimmed)
        prefs.edit()
            .putString(KEY_STATS_JWT_ENC, encoded)
            .putLong(KEY_STATS_UID, uid)
            .apply()
        cachedStatsUid = uid
        cachedStatsJwt = trimmed
    }

    fun getStatsJwt(expectedUid: Long): String? {
        if (expectedUid <= 0L) return null
        if (cachedStatsUid == expectedUid && !cachedStatsJwt.isNullOrBlank()) {
            return cachedStatsJwt
        }
        val storedUid = prefs.getLong(KEY_STATS_UID, 0L)
        if (storedUid != expectedUid) return null
        val encoded = prefs.getString(KEY_STATS_JWT_ENC, null) ?: return null
        return decryptString(encoded)?.also {
            cachedStatsUid = expectedUid
            cachedStatsJwt = it
        }
    }

    fun clearStatsSession() {
        cachedStatsUid = 0L
        cachedStatsJwt = null
        prefs.edit()
            .remove(KEY_STATS_JWT_ENC)
            .remove(KEY_STATS_UID)
            .apply()
    }

    private fun encryptString(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(iv.size + encrypted.size).apply {
            System.arraycopy(iv, 0, this, 0, iv.size)
            System.arraycopy(encrypted, 0, this, iv.size, encrypted.size)
        }
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun decryptString(encoded: String): String? = runCatching {
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        if (payload.size <= GCM_IV_LENGTH) return null
        val iv = payload.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = payload.copyOfRange(GCM_IV_LENGTH, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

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

    private companion object {
        const val PREFS_NAME = "platter_secure_prefs"
        const val KEY_TOKEN_ENC = "oauth_token_enc"
        const val KEY_STATS_JWT_ENC = "stats_jwt_enc"
        const val KEY_STATS_UID = "stats_jwt_uid"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "platter_oauth_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH = 12
    }
}
