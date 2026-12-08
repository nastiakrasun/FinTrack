package com.fintrack.app.data.remote

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.time.Instant
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SessionTokenStore(context: Context) {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val _sessionEmail = MutableStateFlow(preferences.getString(KEY_EMAIL, null))
    val sessionEmail: StateFlow<String?> = _sessionEmail.asStateFlow()
    private var expiredSession = false

    @Synchronized
    fun save(token: String, expiresAtUtc: Instant, email: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val saved = preferences.edit()
            .putString(KEY_CIPHER_TEXT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(KEY_EXPIRY, expiresAtUtc.toString())
            .putString(KEY_EMAIL, email)
            .commit()
        check(saved) { "Could not persist the encrypted session." }
        _sessionEmail.value = email
    }

    @Synchronized
    fun token(): String? {
        val expiresAt = preferences.getString(KEY_EXPIRY, null)
            ?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (expiresAt == null || !expiresAt.isAfter(Instant.now())) {
            expiredSession = preferences.contains(KEY_CIPHER_TEXT) || preferences.contains(KEY_EMAIL)
            clearStoredValues()
            return null
        }
        val ciphertext = preferences.getString(KEY_CIPHER_TEXT, null)
        val iv = preferences.getString(KEY_IV, null)
        if (ciphertext == null || iv == null) {
            clearStoredValues()
            return null
        }
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, Base64.decode(iv, Base64.NO_WRAP))
            )
            String(cipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), Charsets.UTF_8)
        }.getOrElse {
            clear()
            null
        }
    }

    @Synchronized
    fun clear() {
        expiredSession = false
        clearStoredValues()
    }

    @Synchronized
    fun consumeExpiredSession(): Boolean {
        val result = expiredSession
        expiredSession = false
        return result
    }

    private fun clearStoredValues() {
        preferences.edit().remove(KEY_CIPHER_TEXT).remove(KEY_IV).remove(KEY_EXPIRY).remove(KEY_EMAIL).commit()
        _sessionEmail.value = null
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "fintrack_access_token"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_LENGTH_BITS = 128
        const val PREFERENCES = "fintrack_encrypted_session"
        const val KEY_CIPHER_TEXT = "cipher_text"
        const val KEY_IV = "initialization_vector"
        const val KEY_EXPIRY = "expires_at"
        const val KEY_EMAIL = "account_email"
    }
}
