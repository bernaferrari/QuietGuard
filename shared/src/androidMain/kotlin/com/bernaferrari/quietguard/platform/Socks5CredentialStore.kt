package com.bernaferrari.quietguard.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.bernaferrari.quietguard.data.preferences
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stores the SOCKS5 user/password pair encrypted with a per-install AndroidKeyStore key. */
object Socks5CredentialStore {
    @Synchronized
    fun read(context: Context): Pair<String, String> =
        try {
            val file = credentialFile(context)
            if (!file.exists()) {
                migratePlaintextIfPresent(context, file)
            }
            if (!file.exists()) return "" to ""

            val bytes = atomicFile(context).openRead().use { it.readBytes() }
            require(bytes.size > IV_LENGTH) { "Truncated SOCKS5 credential file" }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                key(),
                GCMParameterSpec(TAG_BITS, bytes.copyOfRange(0, IV_LENGTH)),
            )
            val plain = cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH)
            decode(plain)
        } catch (error: GeneralSecurityException) {
            throw IllegalStateException("SOCKS5 credentials could not be decrypted", error)
        } catch (error: IllegalArgumentException) {
            throw IllegalStateException("SOCKS5 credentials could not be decoded", error)
        }

    @Synchronized
    fun write(
        context: Context,
        username: String,
        password: String,
    ) {
        try {
            val file = atomicFile(context)
            if (username.isEmpty() && password.isEmpty()) {
                file.delete()
            } else {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key())
                val iv = cipher.iv
                check(iv.size == IV_LENGTH) { "Unexpected GCM IV length" }
                val encrypted = cipher.doFinal(encode(username, password))
                val output = file.startWrite()
                try {
                    output.write(iv + encrypted)
                    file.finishWrite(output)
                } catch (error: Throwable) {
                    file.failWrite(output)
                    throw error
                }
            }
            val prefs = context.preferences()
            prefs.removeString("socks5_username")
            prefs.removeString("socks5_password")
        } catch (error: GeneralSecurityException) {
            throw IllegalStateException("SOCKS5 credentials could not be encrypted", error)
        }
    }

    private fun migratePlaintextIfPresent(context: Context, file: File) {
        val prefs = context.preferences()
        val username = prefs.getString("socks5_username", "") ?: ""
        val password = prefs.getString("socks5_password", "") ?: ""
        if (username.isNotEmpty() || password.isNotEmpty()) {
            write(context, username, password)
        }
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

actual suspend fun writeSocks5Credentials(username: String, password: String) =
    withContext(Dispatchers.IO) {
        Socks5CredentialStore.write(
            org.koin.core.context.GlobalContext.get().get(),
            username,
            password,
        )
    }
