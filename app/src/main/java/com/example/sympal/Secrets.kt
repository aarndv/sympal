package com.example.sympal

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Each installation owns a non-exportable wrapping key. Never replace unreadable secrets.
object Secrets {
    private const val alias = "sympal.v1"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey(alias, null) as SecretKey? ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    @Synchronized fun save(context: Context, name: String, value: String) {
        val edit = context.getSharedPreferences("vault", 0).edit()
        if (value.isEmpty()) {
            check(edit.remove(name).commit())
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(name.toByteArray())
        val data = cipher.iv + cipher.doFinal(value.toByteArray())
        check(edit.putString(name, Base64.encodeToString(data, Base64.NO_WRAP)).commit())
    }

    @Synchronized fun read(context: Context, name: String): String? {
        val encoded = context.getSharedPreferences("vault", 0).getString(name, null) ?: return null
        val data = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        cipher.updateAAD(name.toByteArray())
        return cipher.doFinal(data, 12, data.size - 12).decodeToString()
    }

    @Synchronized fun database(context: Context, name: String?): String {
        System.loadLibrary("sqlcipher")
        if (name == null) return ""
        val slot = "db.$name"
        read(context, slot)?.let { return it }
        check(!context.getDatabasePath(name).exists())
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(bytes, Base64.NO_WRAP).also { save(context, slot, it) }
    }
}
