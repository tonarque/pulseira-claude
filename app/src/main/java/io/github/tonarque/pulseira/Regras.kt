package io.github.tonarque.pulseira

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max

data class Leitura(val quando: Instant, val valor: Double)

/** Meia hora do dia. Passos nulos significam que nenhum app registrou passos. */
data class Bloco(val inicio: Instant, val passos: Long?, val exercicio: Boolean = false)

data class Noite(val acordou: LocalDate, val bpmMedio: Double)

/** Medidas fora do esperado em sequência. O extremo é o maior ou o menor valor, conforme a regra. */
data class Episodio(val inicio: Instant, val fim: Instant, val medio: Int, val extremo: Int, val medidas: Int)

data class SonoAcelerado(val noite: LocalDate, val medio: Int, val normal: Int)

/**
 * Regras simples e à vista. Nenhuma identifica doença: elas dizem quando vale procurar um médico.
 * Todas exigem repetição, porque uma leitura isolada de pulseira erra bastante.
 *
 * Referências dos limites:
 * - Oxigênio em 92% ou menos, confirmado em nova medida: orientação do NHS (Reino Unido) para oxímetro em casa.
 * - Batimentos acima de 120 ou abaixo de 40 sem atividade por 10 minutos: padrão de aviso do Apple Watch.
 * - Repouso acima de 100 de forma repetida: definição de taquicardia (Mayo Clinic) e motivo usual de consulta.
 * A repetição em 3 de 7 dias é uma escolha deste projeto, sem validação clínica.
 */
object Regras {
    val BLOCO: Duration = Duration.ofMinutes(30)
    const val BPM_MUITO_ALTO = 120.0
    const val BPM_ALTO = 100.0
    const val BPM_MUITO_BAIXO = 40.0
    const val OXIGENIO_BAIXO = 92.0
    const val DIAS_REPETIDOS = 3
    const val NOITES_PARA_COMPARAR = 14
    const val NOITES_SEGUIDAS = 3
    private const val MIN_MEDIDAS = 3
    private const val PASSOS_PARADO = 50L
    private const val PASSOS_ANTES = 300L
    private const val PARTE_FORA = 0.8
    private const val MARGEM_BPM = 8.0
    private val DEZ_MINUTOS = Duration.ofMinutes(10)
    private val VINTE_MINUTOS = Duration.ofMinutes(20)
    private val PAUSA_ENTRE_BATIMENTOS = Duration.ofMinutes(45)
    private val PAUSA_ENTRE_OXIGENIO = Duration.ofMinutes(30)

    fun batimentoMuitoAlto(medidas: List<Leitura>, blocos: List<Bloco>): List<Episodio> =
        episodios(paradas(medidas, blocos), DEZ_MINUTOS) { it > BPM_MUITO_ALTO }

    fun batimentoAlto(medidas: List<Leitura>, blocos: List<Bloco>): List<Episodio> =
        episodios(paradas(medidas, blocos), VINTE_MINUTOS) { it > BPM_ALTO }

    fun batimentoMuitoBaixo(medidas: List<Leitura>): List<Episodio> =
        episodios(medidas.sortedBy { it.quando }, DEZ_MINUTOS, menor = true) { it < BPM_MUITO_BAIXO }

    /** Leituras baixas seguidas, sem nenhuma normal no meio. */
    fun oxigenioBaixo(medidas: List<Leitura>): List<Episodio> =
        sequencias(medidas.sortedBy { it.quando }, PAUSA_ENTRE_OXIGENIO).flatMap { seguidas ->
            val grupos = mutableListOf(mutableListOf<Leitura>())
            seguidas.forEach { if (it.valor <= OXIGENIO_BAIXO) grupos.last() += it else grupos += mutableListOf<Leitura>() }
            grupos.filter { it.size >= MIN_MEDIDAS }.map { episodio(it, menor = true) }
        }

    /** Dias com pelo menos 3 leituras baixas, mesmo que separadas, como quedas durante o sono. */
    fun diasComOxigenioBaixo(medidas: List<Leitura>, fuso: ZoneId): Set<LocalDate> =
        medidas.filter { it.valor <= OXIGENIO_BAIXO }.groupBy { it.quando.atZone(fuso).toLocalDate() }
            .filterValues { it.size >= MIN_MEDIDAS }.keys

    /** Três noites seguidas bem acima da mediana das anteriores. */
    fun sonoAcelerado(noites: List<Noite>): SonoAcelerado? {
        val ordem = noites.sortedBy { it.acordou }
        if (ordem.size < NOITES_PARA_COMPARAR + NOITES_SEGUIDAS) return null
        val recentes = ordem.takeLast(NOITES_SEGUIDAS)
        if (recentes.first().acordou.plusDays(NOITES_SEGUIDAS - 1L) != recentes.last().acordou) return null
        val antes = ordem.dropLast(NOITES_SEGUIDAS).map { it.bpmMedio }
        val normal = mediana(antes)
        val variacao = mediana(antes.map { abs(it - normal) }) * 1.4826
        val limite = normal + max(MARGEM_BPM, 2 * variacao)
        if (recentes.any { it.bpmMedio <= limite }) return null
        return SonoAcelerado(recentes.last().acordou, recentes.map { it.bpmMedio }.average().toInt(), normal.toInt())
    }

    /** Só as medidas com a pessoa parada. Meia hora logo depois de caminhada ou exercício não conta. */
    private fun paradas(medidas: List<Leitura>, blocos: List<Bloco>): List<Leitura> {
        val porInicio = blocos.associateBy { it.inicio }
        val parados = blocos.filter { b ->
            val antes = porInicio[b.inicio - BLOCO]
            !b.exercicio && (b.passos ?: 0) < PASSOS_PARADO && antes?.exercicio != true && (antes?.passos ?: 0) < PASSOS_ANTES
        }.map { it.inicio }.toHashSet()
        val meia = BLOCO.toMillis()
        return medidas.filter { Instant.ofEpochMilli(it.quando.toEpochMilli() / meia * meia) in parados }.sortedBy { it.quando }
    }

    private fun episodios(medidas: List<Leitura>, minimo: Duration, menor: Boolean = false, fora: (Double) -> Boolean): List<Episodio> =
        sequencias(medidas, PAUSA_ENTRE_BATIMENTOS).flatMap { grupo ->
            // Junta valores fora do limite, aceitando no maximo uma medida normal entre eles.
            val trechos = mutableListOf<MutableList<Leitura>>()
            var normais = mutableListOf<Leitura>()
            for (m in grupo) {
                if (!fora(m.valor)) {
                    normais += m
                } else {
                    if (trechos.isEmpty() || normais.size > 1) trechos += mutableListOf<Leitura>() else trechos.last() += normais
                    trechos.last() += m
                    normais = mutableListOf()
                }
            }
            trechos.filter { t ->
                val quantas = t.count { fora(it.valor) }
                quantas >= MIN_MEDIDAS && quantas >= t.size * PARTE_FORA && Duration.between(t.first().quando, t.last().quando) >= minimo
            }.map { episodio(it, menor) }
        }

    private fun episodio(l: List<Leitura>, menor: Boolean) = Episodio(
        inicio = l.first().quando,
        fim = l.last().quando,
        medio = l.map { it.valor }.average().toInt(),
        extremo = (if (menor) l.minOf { it.valor } else l.maxOf { it.valor }).toInt(),
        medidas = l.size,
    )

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
