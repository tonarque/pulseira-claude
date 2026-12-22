package io.github.tonarque.pulseira

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RegrasTest {
    private val t0 = Instant.parse("2026-12-22T17:00:00Z")
    private fun min(m: Int) = t0 + Duration.ofMinutes(m.toLong())
    private fun leituras(vararg v: Pair<Int, Int>) = v.map { (m, x) -> Leitura(min(m), x.toDouble()) }
    private fun blocos(vararg passos: Long?) = passos.mapIndexed { i, p -> Bloco(min(i * 30), p) }

    @Test fun batimentoAltoParadoAvisa() {
        val a = Regras.batimentoParado(leituras(62 to 112, 75 to 114, 90 to 115, 103 to 116), blocos(100, 60, 10, 5))
        assertEquals(Achado.BatimentoParado(min(62), min(103), 114, 4), a)
    }

    @Test fun andandoOuLogoDepoisNaoAvisa() {
        val medidas = leituras(32 to 112, 45 to 114, 55 to 115)
        assertNotNull(Regras.batimentoParado(medidas, blocos(0, 0)))
        assertNull(Regras.batimentoParado(medidas, blocos(0, 900)))
        assertNull(Regras.batimentoParado(medidas, blocos(900, 0)))
        assertNull(Regras.batimentoParado(medidas, listOf(Bloco(min(0), 0, exercicio = true), Bloco(min(30), 0))))
        assertNull("sem dado de passos nao da para saber", Regras.batimentoParado(medidas, emptyList()))
    }

    @Test fun picoCurtoOuIsoladoNaoAvisa() {
        assertNull(Regras.batimentoParado(leituras(0 to 120, 5 to 121, 10 to 122), blocos(0)))
        assertNull(Regras.batimentoParado(leituras(0 to 120, 10 to 70, 20 to 72, 28 to 120, 29 to 121), blocos(0)))
        assertNull(Regras.batimentoParado(leituras(0 to 120, 60 to 120, 120 to 120), blocos(0, 0, 0, 0, 0)))
        assertNull("100 exato nao e acima de 100", Regras.batimentoParado(leituras(0 to 100, 10 to 100, 25 to 100), blocos(0)))
    }

    @Test fun oxigenioSoComRepeticao() {
        assertNull(Regras.oxigenioBaixo(leituras(0 to 99, 10 to 92, 20 to 96, 30 to 92, 40 to 91)))
        assertNull(Regras.oxigenioBaixo(leituras(0 to 90, 60 to 90, 120 to 90)))
        assertEquals(Achado.OxigenioBaixo(min(10), min(30), 89, 3), Regras.oxigenioBaixo(leituras(30 to 89, 0 to 98, 10 to 92, 20 to 91, 40 to 97)))
        assertNull(Regras.oxigenioBaixo(emptyList()))
    }

    private fun noites(vararg bpm: Int) = bpm.mapIndexed { i, b -> Noite(LocalDate.of(2026, 12, 1).plusDays(i.toLong()), b.toDouble()) }
    private val normais = IntArray(14) { 60 + it % 3 }

    @Test fun sonoComparaComOProprioNormal() {
        assertEquals(Achado.SonoAcelerado(LocalDate.of(2026, 12, 17), 71, 61), Regras.sonoAcelerado(noites(*normais, 70, 71, 72)))
        assertNull(Regras.sonoAcelerado(noites(*normais, 70, 65, 72)))
        assertNull("poucas noites", Regras.sonoAcelerado(noites(*normais.copyOf(13), 70, 71, 72)))
        val comFalha = noites(*normais, 70, 71, 72).toMutableList().also { it[it.lastIndex] = it.last().copy(acordou = it.last().acordou.plusDays(2)) }
        assertNull("noites nao seguidas", Regras.sonoAcelerado(comFalha))
    }
}
