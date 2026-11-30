package ru.nikita.smartfill

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local encrypted vault. The AES key is protected by Android Keystore.
 * App lock/biometric is a separate UI gate; this version does not require
 * biometric authentication for each cryptographic operation.
 */
object VaultStore {
    private const val PREFS = "smartfill_vault"
    private const val DATA = "ciphertext"
    private const val IV = "iv"
    private const val ALIAS = "smartfill_aes_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }

    @Synchronized fun load(context: Context): MutableList<LoginEntry> {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val data = p.getString(DATA, null) ?: return mutableListOf()
        val iv = Base64.decode(p.getString(IV, "") ?: "", Base64.NO_WRAP)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            val raw = cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)).toString(Charsets.UTF_8)
            val a = JSONArray(raw)
            MutableList(a.length()) { i -> LoginEntry.fromJson(a.getJSONObject(i)) }
        } catch (_: Exception) { mutableListOf() }
    }

    @Synchronized fun save(context: Context, entries: List<LoginEntry>) {
        val a = JSONArray()
        entries.forEach { a.put(it.json()) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(a.toString().toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(DATA, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP)).apply()
    }

    fun findForPackage(context: Context, packageName: String): List<LoginEntry> =
        load(context).filter { it.domain.equals(packageName, true) || it.domain.endsWith(".$packageName", true) }
}
