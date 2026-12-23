package io.github.tonarque.pulseira

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** O servidor respondeu recusando. */
class RespostaRecusada(val codigo: Int, mensagem: String) : IOException(mensagem)

class Servidor(private val endereco: String) {

    /** Troca a senha por uma chave só deste app, para a senha não ficar guardada no celular. */
    suspend fun parear(senha: String): String =
        JSONObject(pedir("POST", "/api/parear", JSONObject().put("senha", senha).toString())).getString("chave")

    suspend fun enviar(chave: String, corpo: String) {
        pedir("POST", "/api/dados", corpo, chave)
    }

    suspend fun enviarCaderno(chave: String, corpo: String) {
        pedir("POST", "/api/caderno", corpo, chave)
    }

    suspend fun apagarCaderno(chave: String) {
        pedir("DELETE", "/api/caderno", null, chave)
    }

    suspend fun apagarTudo(chave: String) {
        pedir("DELETE", "/api/dados", null, chave)
    }

    private suspend fun pedir(metodo: String, rota: String, corpo: String?, chave: String? = null): String =
        withContext(Dispatchers.IO) {
            val conexao = URL(endereco + rota).openConnection() as HttpURLConnection
            try {
                conexao.requestMethod = metodo
                conexao.connectTimeout = 15_000
                conexao.readTimeout = 30_000
                // Um redirecionamento poderia levar os dados para outro servidor.
                conexao.instanceFollowRedirects = false
                conexao.useCaches = false
                if (chave != null) conexao.setRequestProperty("Authorization", "Bearer $chave")
                if (corpo != null) {
                    val bytes = corpo.toByteArray()
                    conexao.setRequestProperty("Content-Type", "application/json")
                    conexao.doOutput = true
                    conexao.setFixedLengthStreamingMode(bytes.size)
                    conexao.outputStream.use { it.write(bytes) }
                }
                val codigo = conexao.responseCode
                val fluxo = if (codigo in 200..299) conexao.inputStream else conexao.errorStream
                val texto = fluxo?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (codigo !in 200..299) {
                    val motivo = runCatching { JSONObject(texto).getString("error_description") }.getOrNull()
                    throw RespostaRecusada(codigo, motivo ?: "O servidor respondeu com o código $codigo.")
                }
                texto
            } finally {
                conexao.disconnect()
            }
        }
}
