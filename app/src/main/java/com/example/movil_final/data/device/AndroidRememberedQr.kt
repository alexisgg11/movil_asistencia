package com.example.movil_final.data.device

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.movil_final.domain.model.RememberedQr
import com.example.movil_final.domain.repository.RememberedQrStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidRememberedQr(context: Context) : RememberedQrStore {
    private val preferences = context.applicationContext.getSharedPreferences("qr_personal", Context.MODE_PRIVATE)
    private val alias = "asistencia.qr.recordado"

    override fun restore(): RememberedQr? {
        val value = preferences.getString("vinculo", null) ?: return null
        return runCatching {
            val bytes = Base64.decode(value, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            val decoded = cipher.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8)
            val fields = decoded.split(':', limit = 2)
            if (fields.size != 2 || !fields[0].matches(Regex("[0-9]{8}"))) null
            else RememberedQr(fields[0], fields[1])
        }.getOrElse {
            remember(null)
            null
        }
    }

    override fun remember(value: RememberedQr?) {
        if (value == null) {
            preferences.edit().remove("vinculo").apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encoded = cipher.doFinal("${value.dni}:${value.token}".toByteArray(Charsets.UTF_8))
        preferences.edit().putString("vinculo", Base64.encodeToString(cipher.iv + encoded, Base64.NO_WRAP)).apply()
    }

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }
}
