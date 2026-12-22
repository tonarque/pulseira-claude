package io.github.tonarque.pulseira

import java.time.LocalDate

enum class Metrica(val nome: String, val unidade: String, val valor: (Dia) -> Double?) {
    PASSOS("Passos", "passos", { it.passos?.toDouble() }),
    BATIMENTOS("Batimentos", "bpm", { it.bpmMedio?.toDouble() }),
    OXIGENIO("Oxigênio", "%", { it.oxigenioMedio }),
    SONO("Sono", "", { it.sonoMinutos?.toDouble() });

    fun formatar(v: Double): String = when (this) {
        PASSOS -> Resumo.numero(v)
        BATIMENTOS -> Resumo.numero(v)
        OXIGENIO -> Resumo.decimal(v)
        SONO -> Resumo.duracao(Math.round(v))
    }

    fun comUnidade(v: Double): String = formatar(v) + when (this) {
        OXIGENIO -> "%"
        SONO -> ""
        else -> " $unidade"
    }
}

data class Comparacao(
    val media: Double?,
    val anterior: Double?,
    val diasComDados: Int,
    val menor: Double?,
    val maior: Double?,
) {
    val variacao: Double? get() = if (media != null && anterior != null) media - anterior else null
}

object Analise {
    /** Com menos dias que isso, comparar dois períodos engana mais do que ajuda. */
    const val MINIMO_PARA_COMPARAR = 3

    /** Período de [quantos] dias que termina em [ate], comparado com o período igual logo antes. */
    fun comparar(dias: List<Dia>, metrica: Metrica, ate: LocalDate, quantos: Int): Comparacao {
        fun valores(fim: LocalDate) = dias
            .filter { it.data > fim.minusDays(quantos.toLong()) && it.data <= fim }
            .mapNotNull(metrica.valor)
        val atual = valores(ate)
        val antes = valores(ate.minusDays(quantos.toLong()))
        val compara = atual.size >= MINIMO_PARA_COMPARAR && antes.size >= MINIMO_PARA_COMPARAR
        val menores = dias.filter { it.data > ate.minusDays(quantos.toLong()) && it.data <= ate }
        val (menor, maior) = when (metrica) {
            Metrica.BATIMENTOS -> menores.mapNotNull { it.bpmMin }.minOrNull()?.toDouble() to menores.mapNotNull { it.bpmMax }.maxOrNull()?.toDouble()
            Metrica.OXIGENIO -> menores.mapNotNull { it.oxigenioMin }.minOrNull() to null
            else -> atual.minOrNull() to atual.maxOrNull()
        }
        return Comparacao(
            media = atual.takeIf { it.isNotEmpty() }?.average(),
            anterior = antes.takeIf { compara }?.average(),
            diasComDados = atual.size,
            menor = menor,
            maior = maior,
        )
    }

    /** Descreve sem dizer se é bom ou ruim, porque isso depende da pessoa. */
    fun frase(metrica: Metrica, c: Comparacao, quantos: Int): String {
        val v = c.variacao ?: return if (c.media == null) "Sem dados neste período" else "Ainda não há dias suficientes para comparar"
        val margem = when (metrica) {
            Metrica.PASSOS -> 250.0
            Metrica.BATIMENTOS -> 2.0
            Metrica.OXIGENIO -> 0.5
            Metrica.SONO -> 10.0
        }
        if (kotlin.math.abs(v) < margem) return "Parecido com os $quantos dias anteriores"
        val quanto = metrica.comUnidade(kotlin.math.abs(v))
        return "$quanto ${if (v > 0) "a mais" else "a menos"} que nos $quantos dias anteriores"
    }
}
