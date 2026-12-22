package io.github.tonarque.pulseira

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.max

data class Leitura(val quando: Instant, val valor: Double)

/** Meia hora do dia. Passos nulos significam que nenhum app registrou passos. */
data class Bloco(val inicio: Instant, val passos: Long?, val exercicio: Boolean = false)

data class Noite(val acordou: LocalDate, val bpmMedio: Double)

sealed interface Achado {
    /** Batimentos altos com quase nenhum passo. */
    data class BatimentoParado(val inicio: Instant, val fim: Instant, val medio: Int, val medidas: Int) : Achado

    /** Oxigênio baixo em leituras seguidas. */
    data class OxigenioBaixo(val inicio: Instant, val fim: Instant, val menor: Int, val medidas: Int) : Achado

    /** Batimentos do sono acima do normal da própria pessoa. */
    data class SonoAcelerado(val noite: LocalDate, val medio: Int, val normal: Int) : Achado
}

/**
 * Regras simples e à vista. Nenhuma identifica doença: elas só dizem que vale olhar de novo.
 * Todas exigem repetição, porque uma leitura isolada de pulseira erra bastante.
 */
object Regras {
    val BLOCO: Duration = Duration.ofMinutes(30)
    const val BPM_ALTO = 100.0
    const val OXIGENIO_BAIXO = 92.0
    const val NOITES_PARA_COMPARAR = 14
    const val NOITES_SEGUIDAS = 3
    private const val MIN_MEDIDAS = 3
    private const val PASSOS_PARADO = 50L
    private const val PASSOS_ANTES = 300L
    private const val PARTE_ALTA = 0.8
    private const val MARGEM_BPM = 8.0
    private val DURACAO_MINIMA = Duration.ofMinutes(20)
    private val PAUSA_ENTRE_BATIMENTOS = Duration.ofMinutes(45)
    private val PAUSA_ENTRE_OXIGENIO = Duration.ofMinutes(30)

    /** O caso mais recente, ou nulo. Meia hora logo depois de caminhada ou exercício não conta. */
    fun batimentoParado(medidas: List<Leitura>, blocos: List<Bloco>): Achado.BatimentoParado? {
        val porInicio = blocos.associateBy { it.inicio }
        val parados = blocos.filter { b ->
            val antes = porInicio[b.inicio - BLOCO]
            !b.exercicio && (b.passos ?: 0) < PASSOS_PARADO && antes?.exercicio != true && (antes?.passos ?: 0) < PASSOS_ANTES
        }
        val nesses = medidas.sortedBy { it.quando }
            .filter { m -> parados.any { m.quando >= it.inicio && m.quando < it.inicio + BLOCO } }
        return sequencias(nesses, PAUSA_ENTRE_BATIMENTOS).mapNotNull { grupo ->
            // Do primeiro ao ultimo valor alto, aceitando poucas medidas normais no meio.
            val trecho = grupo.dropWhile { it.valor <= BPM_ALTO }.dropLastWhile { it.valor <= BPM_ALTO }
            val altas = trecho.count { it.valor > BPM_ALTO }
            if (altas < MIN_MEDIDAS || altas < trecho.size * PARTE_ALTA || duracao(trecho) < DURACAO_MINIMA) null
            else Achado.BatimentoParado(trecho.first().quando, trecho.last().quando, media(trecho).toInt(), trecho.size)
        }.lastOrNull()
    }

    fun oxigenioBaixo(medidas: List<Leitura>): Achado.OxigenioBaixo? {
        val grupos = mutableListOf<List<Leitura>>()
        for (seguidas in sequencias(medidas.sortedBy { it.quando }, PAUSA_ENTRE_OXIGENIO)) {
            var atual = mutableListOf<Leitura>()
            for (m in seguidas) {
                if (m.valor <= OXIGENIO_BAIXO) atual += m
                else {
                    grupos += atual
                    atual = mutableListOf()
                }
            }
            grupos += atual
        }
        return grupos.lastOrNull { it.size >= MIN_MEDIDAS }
            ?.let { g -> Achado.OxigenioBaixo(g.first().quando, g.last().quando, g.minOf { it.valor }.toInt(), g.size) }
    }

    /** Três noites seguidas bem acima da mediana das anteriores. */
    fun sonoAcelerado(noites: List<Noite>): Achado.SonoAcelerado? {
        val ordem = noites.sortedBy { it.acordou }
        if (ordem.size < NOITES_PARA_COMPARAR + NOITES_SEGUIDAS) return null
        val recentes = ordem.takeLast(NOITES_SEGUIDAS)
        if (recentes.first().acordou.plusDays(NOITES_SEGUIDAS - 1L) != recentes.last().acordou) return null
        val antes = ordem.dropLast(NOITES_SEGUIDAS).map { it.bpmMedio }
        val normal = mediana(antes)
        val variacao = mediana(antes.map { kotlin.math.abs(it - normal) }) * 1.4826
        val limite = normal + max(MARGEM_BPM, 2 * variacao)
        if (recentes.any { it.bpmMedio <= limite }) return null
        return Achado.SonoAcelerado(recentes.last().acordou, recentes.map { it.bpmMedio }.average().toInt(), normal.toInt())
    }

    private fun duracao(l: List<Leitura>) = Duration.between(l.first().quando, l.last().quando)

    private fun media(l: List<Leitura>) = l.map { it.valor }.average()

    private fun mediana(valores: List<Double>): Double {
        val v = valores.sorted()
        return if (v.size % 2 == 1) v[v.size / 2] else (v[v.size / 2 - 1] + v[v.size / 2]) / 2
    }

    /** Separa onde houver um intervalo longo sem medida. */
    private fun sequencias(medidas: List<Leitura>, pausa: Duration): List<List<Leitura>> {
        val grupos = mutableListOf<MutableList<Leitura>>()
        for (m in medidas) {
            val ultimo = grupos.lastOrNull()
            if (ultimo != null && Duration.between(ultimo.last().quando, m.quando) <= pausa) ultimo += m else grupos += mutableListOf(m)
        }
        return grupos
    }
}
