package com.jarvis.assistant

import android.content.Context
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts small secrets with an AES-256 key held by Android Keystore.
 * Ciphertext is stored in app-private SharedPreferences; the key is non-exportable.
 */
internal object SecurePreferences {
    private const val STORE = "jarvis_secure"
    private const val KEY_ALIAS = "jarvis_api_key_aes_gcm"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    @Synchronized
    fun put(context: Context, name: String, value: String) {
        if (value.isEmpty()) {
            remove(context, name)
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(cipher.iv.size + encrypted.size)
        System.arraycopy(cipher.iv, 0, packed, 0, cipher.iv.size)
        System.arraycopy(encrypted, 0, packed, cipher.iv.size, encrypted.size)
        check(context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
            .putString(name, Base64.encodeToString(packed, Base64.NO_WRAP)).commit()) {
            "Could not persist encrypted secret"
        }
    }

    @Synchronized
    fun get(context: Context, name: String): String? {
        val encoded = context.getSharedPreferences(STORE, Context.MODE_PRIVATE).getString(name, null) ?: return null
        val packed = try { Base64.decode(encoded, Base64.NO_WRAP) } catch (_: Exception) { return null }
        if (packed.size <= 12) return null
        val iv = packed.copyOfRange(0, 12)
        val encrypted = packed.copyOfRange(12, packed.size)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun remove(context: Context, name: String) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().remove(name).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance("AES", ANDROID_KEYSTORE)
        val spec = android.security.keystore.KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}

internal fun loadSecureApiKey(context: Context, legacyPrefs: android.content.SharedPreferences): String {
    SecurePreferences.get(context, "openai_api_key")?.let { return it }
    // One-time migration from 0.6.x plaintext app-private preferences to Keystore encryption.
    val legacy = legacyPrefs.getString("ai_key", null).orEmpty()
    if (legacy.isNotBlank()) {
        return try {
            SecurePreferences.put(context, "openai_api_key", legacy)
            legacyPrefs.edit().remove("ai_key").apply()
            legacy
        } catch (_: Exception) {
            // Do not silently continue using the old plaintext secret.
            ""
        }
    }
    return ""
}

/** Loads only the Gemini credential. OpenAI credentials are deliberately not reused. */
internal fun loadSecureGeminiApiKey(context: Context): String =
    SecurePreferences.get(context, "gemini_api_key").orEmpty()
