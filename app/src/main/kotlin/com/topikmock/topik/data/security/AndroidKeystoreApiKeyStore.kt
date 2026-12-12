package com.topikmock.topik.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.topikmock.topik.domain.gateway.AiProvider
import com.topikmock.topik.domain.gateway.ApiKeyProvider
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.first

private val Context.secretKeyDataStore: DataStore<Preferences> by preferencesDataStore(name = "TopikMock_secrets")

/**
 * Encrypts the user's Gemini and OpenRouter API keys with an Android Keystore AES-256-GCM key
 * and stores only IV + ciphertext in DataStore.
 */
class AndroidKeystoreApiKeyStore(private val context: Context) : ApiKeyProvider {
    private val geminiKeyPref = stringPreferencesKey("encrypted_gemini_api_key")
    private val openRouterKeyPref = stringPreferencesKey("encrypted_openrouter_api_key")

    override suspend fun getApiKey(): String? = getApiKeyForProvider(AiProvider.GEMINI_DIRECT)

    override suspend fun saveApiKey(rawKey: String) = saveApiKeyForProvider(AiProvider.GEMINI_DIRECT, rawKey)

    override suspend fun clearApiKey() {
        context.secretKeyDataStore.edit { prefs ->
            prefs.remove(geminiKeyPref)
        }
    }

    override suspend fun getApiKeyForProvider(provider: AiProvider): String? {
        val encoded = context.secretKeyDataStore.data.first()[prefFor(provider)]
        val parts = encoded?.split(SEPARATOR, limit = 2).orEmpty()
        return if (parts.size == 2) decryptParts(parts[0], parts[1]) else null
    }

    override suspend fun saveApiKeyForProvider(provider: AiProvider, rawKey: String) {
        val pref = prefFor(provider)
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            context.secretKeyDataStore.edit { prefs -> prefs.remove(pref) }
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val cipherBytes = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
        val ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val cipherBase64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        context.secretKeyDataStore.edit { prefs ->
            prefs[pref] = "$ivBase64$SEPARATOR$cipherBase64"
        }
    }

    private fun prefFor(provider: AiProvider): Preferences.Key<String> = when (provider) {
        AiProvider.GEMINI_DIRECT -> geminiKeyPref
        AiProvider.OPEN_ROUTER -> openRouterKeyPref
    }

    private fun decryptParts(ivB64: String, cipherB64: String): String? = try {
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        val cipherText = Base64.decode(cipherB64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(cipherText), StandardCharsets.UTF_8).takeIf { it.isNotBlank() }
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(AES_KEY_BITS)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "TopikMock_gemini_api_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val AES_KEY_BITS = 256
        private const val SEPARATOR = ":"
    }
}
