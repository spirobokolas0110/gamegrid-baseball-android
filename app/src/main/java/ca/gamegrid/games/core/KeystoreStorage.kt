package ca.gamegrid.games.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The token is a key to the user's games: it's stored encrypted, with a key that never leaves this phone's keystore. */
class KeystoreStorage(context: Context) : SessionStorage {
    private val preferences = context.getSharedPreferences("gamegrid_baseball", Context.MODE_PRIVATE)

    override var server: String?
        get() = preferences.getString("server", null)
        set(value) = preferences.edit().putString("server", value).apply()

    override var session: Session?
        get() = try {
            preferences.getString("session", null)?.let { Json.decodeFromString<Session>(decrypt(it)) }
        } catch (_: GeneralSecurityException) {
            null            // for example restored on another phone: sign in again
        } catch (_: IllegalArgumentException) {
            null
        }
        set(value) = preferences.edit().apply {
            if (value == null) remove("session") else putString("session", encrypt(Json.encodeToString(value)))
        }.apply()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(text: String): String {
        val bytes = Base64.decode(text, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV)) }
        return cipher.doFinal(bytes, IV, bytes.size - IV).decodeToString()
    }

    private companion object {
        const val ALIAS = "baseball_session"
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
