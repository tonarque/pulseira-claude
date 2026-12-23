package io.github.tonarque.pulseira

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Valores de um dia. Nulo significa "sem dado", que é diferente de zero. */
data class Dia(
    val data: LocalDate,
    val passos: Long? = null,
    val bpmMin: Long? = null,
    val bpmMedio: Long? = null,
    val bpmMax: Long? = null,
    val oxigenioMin: Double? = null,
    val oxigenioMedio: Double? = null,
    val sonoMinutos: Long? = null,
    val distanciaMetros: Double? = null,
    val caloriasAtivas: Double? = null,
) {
    val temDados get() = passos != null || bpmMedio != null || oxigenioMedio != null || sonoMinutos != null
}

object Resumo {
    private val formatoData = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val ptBr = Locale.forLanguageTag("pt-BR")

    fun numero(v: Double): String = String.format(ptBr, "%,.0f", v)

    fun decimalFixo(v: Double, casas: Int): String = String.format(ptBr, "%.${casas}f", v)

    fun decimal(v: Double): String = String.format(ptBr, "%.1f", v)

    fun tempo(minutos: Int): String = if (minutos < 60) "$minutos min" else if (minutos % 60 == 0) "${minutos / 60} h" else "${minutos / 60} h ${minutos % 60} min"

    fun duracao(minutos: Long): String = "${minutos / 60}h%02d".format(minutos % 60)

    fun dia(d: Dia): String {
        val partes = mutableListOf<String>()
        d.passos?.let { partes += "passos " + String.format(ptBr, "%,d", it) }
        if (d.bpmMin != null && d.bpmMedio != null && d.bpmMax != null) {
            partes += "batimentos ${d.bpmMin}/${d.bpmMedio}/${d.bpmMax} bpm (mín/média/máx)"
        }
        if (d.oxigenioMin != null && d.oxigenioMedio != null) {
            partes += String.format(ptBr, "oxigênio %.0f%% mín, %.1f%% média", d.oxigenioMin, d.oxigenioMedio)
        }
        d.sonoMinutos?.let { partes += "sono " + duracao(it) }
        val texto = if (partes.isEmpty()) "sem dados" else partes.joinToString("; ")
        return "${d.data.format(formatoData)}: $texto"
    }

    fun texto(dias: List<Dia>, tipos: List<String>): String = buildString {
        appendLine("Resumo da pulseira (Conexão Saúde)")
        appendLine("Dados de pulseira, sem valor de diagnóstico. \"Sem dados\" não significa zero.")
        appendLine()
        dias.forEach { appendLine(dia(it)) }
        appendLine()
        appendLine("Tipos de dados recebidos:")
        tipos.forEach { appendLine("- $it") }
    }
}
