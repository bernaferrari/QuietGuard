package com.bernaferrari.quietguard.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bernaferrari.quietguard.data.PreferenceKeys
import com.bernaferrari.quietguard.data.preferences
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A single preference snapshot keeps the endpoint and credentials paired during a save. */
class Socks5Proxy(
    val address: String,
    val port: Int,
    val username: String,
    val password: String,
)

object Socks5CredentialStore {
    @Synchronized
    fun readConfig(context: Context): Socks5Proxy? {
        val preferences = context.preferences()
        val snapshot = preferences.data.value
        if (snapshot[booleanPreferencesKey(PreferenceKeys.SOCKS5_ENABLED.name)] != true) return null
        val encrypted = snapshot[stringPreferencesKey(PreferenceKeys.SOCKS5_CREDENTIALS)]
        val credentials = when {
            encrypted == "" -> "" to ""
            encrypted != null -> decrypt(Base64.decode(encrypted, Base64.NO_WRAP))
            credentialFile(context).exists() ->
                decrypt(atomicFile(context).openRead().use { it.readBytes() })
            else -> {
                val user = snapshot[stringPreferencesKey("socks5_username")].orEmpty()
                val pass = snapshot[stringPreferencesKey("socks5_password")].orEmpty()
                if (user.isNotEmpty() || pass.isNotEmpty()) {
                    preferences.migrateProxyCredentials(encrypt(user, pass))
                }
                user to pass
            }
        }
        return Socks5Proxy(
            address = snapshot[stringPreferencesKey(PreferenceKeys.SOCKS5_ADDRESS)].orEmpty(),
            port = snapshot[stringPreferencesKey(PreferenceKeys.SOCKS5_PORT)]?.toIntOrNull() ?: 0,
            username = credentials.first,
            password = credentials.second,
        )
    }

    private fun decrypt(bytes: ByteArray): Pair<String, String> {
        require(bytes.size > IV_LENGTH) { "Truncated SOCKS5 credentials" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(),
            GCMParameterSpec(TAG_BITS, bytes.copyOfRange(0, IV_LENGTH)),
        )
        return decode(cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH))
    }

    @Synchronized
    internal fun encrypt(username: String, password: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        check(cipher.iv.size == IV_LENGTH) { "Unexpected GCM IV length" }
        return Base64.encodeToString(
            cipher.iv + cipher.doFinal(encode(username, password)),
            Base64.NO_WRAP,
        )
    }

    @Synchronized
    internal fun deleteLegacyFile(context: Context) {
        atomicFile(context).delete()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator =
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun encode(username: String, password: String): ByteArray {
        val user = username.toByteArray(StandardCharsets.UTF_8)
        val pass = password.toByteArray(StandardCharsets.UTF_8)
        return ByteBuffer.allocate(8 + user.size + pass.size)
            .putInt(user.size)
            .put(user)
            .putInt(pass.size)
            .put(pass)
            .array()
    }

    private fun decode(bytes: ByteArray): Pair<String, String> {
        val buffer = ByteBuffer.wrap(bytes)
        require(bytes.size >= 8) { "Incomplete credential payload" }
        val userSize = buffer.int
        require(userSize >= 0 && userSize <= buffer.remaining() - 4) { "Invalid username length" }
        val user = ByteArray(userSize).also(buffer::get)
        val passSize = buffer.int
        require(passSize >= 0 && passSize == buffer.remaining()) { "Invalid password length" }
        val pass = ByteArray(passSize).also(buffer::get)
        return String(user, StandardCharsets.UTF_8) to String(pass, StandardCharsets.UTF_8)
    }

    private fun credentialFile(context: Context): File =
        File(context.noBackupFilesDir, CREDENTIAL_FILE)

    private fun atomicFile(context: Context): AtomicFile = AtomicFile(credentialFile(context))

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "quietguard_socks5_credentials"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val CREDENTIAL_FILE = "socks5_credentials.bin"
    private const val IV_LENGTH = 12
    private const val TAG_BITS = 128
}

internal actual suspend fun encryptSocks5Credentials(username: String, password: String): String =
    withContext(Dispatchers.IO) { Socks5CredentialStore.encrypt(username, password) }

internal actual suspend fun removeLegacySocks5Credentials() =
    withContext(Dispatchers.IO) {
        Socks5CredentialStore.deleteLegacyFile(org.koin.core.context.GlobalContext.get().get())
    }
