package com.example.data.prefs

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class TelegramConfig(
    val botToken: String = "",
    val chatId: String = "",
    val customApiBaseUrl: String = "",
    val botUsername: String = "",
) {
    val isConfigured: Boolean
        get() = botToken.isNotBlank() && chatId.isNotBlank()

    val effectiveBaseUrl: String
        get() = customApiBaseUrl.trim().trimEnd('/').ifBlank { "https://api.telegram.org" }

    val maxUploadBytes: Long
        get() = if (customApiBaseUrl.isBlank()) 50L * 1024L * 1024L else 2000L * 1024L * 1024L
}

class SecureTokenStore(context: Context) {

    private val prefs = context.getSharedPreferences("namao_secure_vault", Context.MODE_PRIVATE)
    private val keyAlias = "namao_vault_aes256_gcm"

    private val _telegramConfig = MutableStateFlow(readTelegramConfigInternal())
    val telegramConfig: StateFlow<TelegramConfig> = _telegramConfig.asStateFlow()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + cipherBytes.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String?): String? {
        if (encoded.isNullOrBlank()) return null
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun saveCookieBundle(siteKey: String, netscapeTxt: String, cookieHeader: String) {
        prefs.edit()
            .putString("cookie_txt_$siteKey", encrypt(netscapeTxt))
            .putString("cookie_hdr_$siteKey", encrypt(cookieHeader))
            .apply()
    }

    fun getCookieHeader(siteKey: String): String? {
        return decrypt(prefs.getString("cookie_hdr_$siteKey", null))
    }

    fun getNetscapeCookiesTxt(siteKey: String): String? {
        return decrypt(prefs.getString("cookie_txt_$siteKey", null))
    }

    fun deleteCookieBundle(siteKey: String) {
        prefs.edit()
            .remove("cookie_txt_$siteKey")
            .remove("cookie_hdr_$siteKey")
            .apply()
    }

    fun clearAllCookies(siteKeys: List<String>) {
        val editor = prefs.edit()
        siteKeys.forEach { key ->
            editor.remove("cookie_txt_$key")
            editor.remove("cookie_hdr_$key")
        }
        editor.apply()
    }

    fun saveTelegramConfig(config: TelegramConfig) {
        prefs.edit()
            .putString("tg_bot_token", if (config.botToken.isBlank()) "" else encrypt(config.botToken.trim()))
            .putString("tg_chat_id", if (config.chatId.isBlank()) "" else encrypt(config.chatId.trim()))
            .putString("tg_base_url", config.customApiBaseUrl.trim())
            .putString("tg_bot_user", config.botUsername.trim())
            .apply()
        _telegramConfig.value = config.copy(
            botToken = config.botToken.trim(),
            chatId = config.chatId.trim(),
            customApiBaseUrl = config.customApiBaseUrl.trim(),
            botUsername = config.botUsername.trim(),
        )
    }

    fun clearTelegramConfig() {
        prefs.edit()
            .remove("tg_bot_token")
            .remove("tg_chat_id")
            .remove("tg_base_url")
            .remove("tg_bot_user")
            .apply()
        _telegramConfig.value = TelegramConfig()
    }

    private fun readTelegramConfigInternal(): TelegramConfig {
        return TelegramConfig(
            botToken = decrypt(prefs.getString("tg_bot_token", null)).orEmpty(),
            chatId = decrypt(prefs.getString("tg_chat_id", null)).orEmpty(),
            customApiBaseUrl = prefs.getString("tg_base_url", "").orEmpty(),
            botUsername = prefs.getString("tg_bot_user", "").orEmpty(),
        )
    }
}
