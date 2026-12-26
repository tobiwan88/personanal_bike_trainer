package io.github.tobiwan88.velopace.home

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class SourceKey(context: Context, private val alias: String) {
    private val file = File(context.noBackupFilesDir, alias)
    val active get() = file.exists()

    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun save(value: String) {
        val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build(),
        )
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, generator.generateKey())
        file.writeBytes(cipher.iv + cipher.doFinal(value.encodeToByteArray()))
    }

    fun read(): String {
        val bytes = file.readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, store().getKey(alias, null) as SecretKey, GCMParameterSpec(128, bytes, 0, 12))
        return cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
    }

    fun delete() {
        store().deleteEntry(alias)
        check(!active || file.delete())
    }
}
