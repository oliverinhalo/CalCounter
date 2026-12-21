package app.calcounter.data.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Holds the user's Claude API key, encrypted with a key that never leaves the phone's secure hardware. */
class SecretStore(context: Context) {
    // Kept out of the no-backup-excluded settings file on purpose: ciphertext is useless on another device.
    private val file = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)
    private val _hasClaudeKey = MutableStateFlow(file.contains(CLAUDE))
    val hasClaudeKey: StateFlow<Boolean> = _hasClaudeKey.asStateFlow()

    fun saveClaudeKey(value: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, masterKey()) }
        val sealed = cipher.iv + cipher.doFinal(value.trim().toByteArray())
        file.edit { putString(CLAUDE, Base64.encodeToString(sealed, Base64.NO_WRAP)) }
        _hasClaudeKey.value = true
    }

    fun clearClaudeKey() {
        file.edit { remove(CLAUDE) }
        _hasClaudeKey.value = false
    }

    /** @return null when no key is saved or it can no longer be decrypted, for example after a restore. */
    fun claudeKey(): String? {
        val sealed = file.getString(CLAUDE, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
            String(cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES))
        } catch (_: GeneralSecurityException) {
            clearClaudeKey()
            null
        }
    }

    private fun masterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "calcounter-secrets"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val CLAUDE = "claude_key"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
