package io.github.tonarque.pulseira

import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

/** Horários em milissegundos desde 1970. */
data class Amostra(val inicio: Long, val fim: Long, val valor: Double)

/** Um registro do Conexão Saúde no formato do servidor. O desvio é o fuso, em minutos. */
data class Registro(
    val registro: String,
    val tipo: String,
    val origem: String,
    val desvio: Int,
    val amostras: List<Amostra>,
)

object Envio {
    const val MAX_AMOSTRAS = 500

    /** Aceita só https e devolve apenas a origem, sem caminho. Nulo se o endereço não servir. */
    fun endereco(texto: String): String? {
        val limpo = texto.trim()
        val uri = runCatching { URI(if ("://" in limpo) limpo else "https://$limpo") }.getOrNull() ?: return null
        val host = uri.host ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.userInfo != null || "." !in host) return null
        return "https://" + host.lowercase() + if (uri.port == -1 || uri.port == 443) "" else ":${uri.port}"
    }

    /** Registros muito detalhados viram médias de trechos seguidos, para caber em um envio. */
    fun reduzir(amostras: List<Amostra>, max: Int = MAX_AMOSTRAS): List<Amostra> {
        if (amostras.size <= max) return amostras
        val trecho = (amostras.size + max - 1) / max
        return amostras.chunked(trecho) { t -> Amostra(t.first().inicio, t.last().fim, t.map { it.valor }.average()) }
    }

    /** Divide em lotes sem separar as amostras de um mesmo registro. */
    fun lotes(registros: List<Registro>, max: Int = MAX_AMOSTRAS): List<List<Registro>> {
        val lotes = mutableListOf<List<Registro>>()
        var atual = mutableListOf<Registro>()
        var total = 0
        for (r in registros) {
            val tamanho = maxOf(1, r.amostras.size)
            if (atual.isNotEmpty() && total + tamanho > max) {
                lotes += atual
                atual = mutableListOf()
                total = 0
            }
            atual += r
            total += tamanho
        }
        if (atual.isNotEmpty()) lotes += atual
        return lotes
    }

    fun json(registros: List<Registro> = emptyList(), dias: List<Dia> = emptyList(), apagados: List<String> = emptyList()): String =
        JSONObject()
            .put("registros", JSONArray(registros.map { r ->
                JSONObject().put("registro", r.registro).put("tipo", r.tipo).put("origem", r.origem).put("desvio", r.desvio)
                    .put("amostras", JSONArray(r.amostras.map { JSONArray(listOf(it.inicio, it.fim, it.valor)) }))
            }))
            .put("dias", JSONArray(dias.map(::dia)))
            .put("apagados", JSONArray(apagados))
            .toString()

    private fun dia(d: Dia) = JSONObject().put("data", d.data.toString())
        .putOpt("passos", d.passos)
        .putOpt("bpm_min", d.bpmMin).putOpt("bpm_medio", d.bpmMedio).putOpt("bpm_max", d.bpmMax)
        .putOpt("oxigenio_min", d.oxigenioMin).putOpt("oxigenio_medio", d.oxigenioMedio)
        .putOpt("sono_minutos", d.sonoMinutos)
}
