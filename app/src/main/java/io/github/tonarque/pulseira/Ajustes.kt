package io.github.tonarque.pulseira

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

private const val COFRE = "AndroidKeyStore"
private const val APELIDO = "chave_servidor"
private const val CIFRA = "AES/GCM/NoPadding"

/** Conexão com o servidor. A chave de acesso fica cifrada pelo cofre do Android. */
class Ajustes(contexto: Context) {
    private val dados = contexto.getSharedPreferences("servidor", Context.MODE_PRIVATE)

    val endereco: String? get() = dados.getString("endereco", null)
    val conectado: Boolean get() = endereco != null && dados.contains("chave")

    /** Ponto em que a última leitura parou, e os tipos que ela cobria. */
    val marcador: String? get() = dados.getString("marcador", null)
    val tiposDoMarcador: Set<String> get() = dados.getStringSet("tipos", null).orEmpty().toSet()

    /** Perfil, diário e comida só vão ao servidor se a pessoa ligar. */
    val enviarCaderno: Boolean get() = dados.getBoolean("caderno", false)
    val resumoDoCaderno: Int get() = dados.getInt("caderno_resumo", 0)

    fun mudarCaderno(enviar: Boolean) = dados.edit {
        putBoolean("caderno", enviar)
        remove("caderno_resumo")
    }

    fun registrarCaderno(resumo: Int) = dados.edit { putInt("caderno_resumo", resumo) }

    val ultimoEnvio: Long get() = dados.getLong("ultimo_envio", 0)
    val ultimoErro: String? get() = dados.getString("ultimo_erro", null)

    fun conectar(endereco: String, chave: String) {
        val cifra = Cipher.getInstance(CIFRA).apply { init(Cipher.ENCRYPT_MODE, segredo()) }
        val texto = cifra.doFinal(chave.toByteArray())
        dados.edit {
            clear()
            putString("endereco", endereco)
            putString("chave", Base64.encodeToString(cifra.iv + texto, Base64.NO_WRAP))
        }
    }

    /** Nulo quando não há conexão ou quando o Android invalidou o cofre. */
    fun chave(): String? {
        val guardado = dados.getString("chave", null) ?: return null
        return try {
            val bytes = Base64.decode(guardado, Base64.NO_WRAP)
            val cifra = Cipher.getInstance(CIFRA)
            cifra.init(Cipher.DECRYPT_MODE, segredo(), GCMParameterSpec(128, bytes, 0, 12))
            String(cifra.doFinal(bytes, 12, bytes.size - 12))
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    fun registrarEnvio(marcador: String, tipos: Set<String>) = dados.edit {
        putString("marcador", marcador)
        putStringSet("tipos", tipos)
        putLong("ultimo_envio", System.currentTimeMillis())
        remove("ultimo_erro")
    }

    fun registrarErro(mensagem: String) = dados.edit { putString("ultimo_erro", mensagem) }

    fun desconectar() = dados.edit { clear() }

    private fun segredo(): SecretKey {
        val cofre = KeyStore.getInstance(COFRE).apply { load(null) }
        (cofre.getKey(APELIDO, null) as? SecretKey)?.let { return it }
        val gerador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, COFRE)
        gerador.init(
            KeyGenParameterSpec.Builder(APELIDO, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gerador.generateKey()
    }
}
