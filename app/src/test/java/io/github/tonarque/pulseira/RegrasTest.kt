package io.github.tonarque.pulseira

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegrasTest {
    private val t0 = Instant.parse("2026-12-22T17:00:00Z")
    private fun min(m: Int) = t0 + Duration.ofMinutes(m.toLong())
    private fun leituras(vararg v: Pair<Int, Int>) = v.map { (m, x) -> Leitura(min(m), x.toDouble()) }
    private fun blocos(vararg passos: Long?) = passos.mapIndexed { i, p -> Bloco(min(i * 30), p) }

    @Test fun acimaDe100ParadoContaMasNaoEUrgente() {
        val m = leituras(62 to 112, 75 to 114, 90 to 115, 103 to 116)
        val b = blocos(100, 60, 10, 5)
        assertEquals(listOf(Episodio(min(62), min(103), 114, 116, 4)), Regras.batimentoAlto(m, b))
        assertTrue(Regras.batimentoMuitoAlto(m, b).isEmpty())
    }

    @Test fun acimaDe120ParadoEUrgente() {
        val m = leituras(1 to 130, 6 to 128, 12 to 135)
        assertEquals(listOf(Episodio(min(1), min(12), 131, 135, 3)), Regras.batimentoMuitoAlto(m, blocos(0)))
        assertTrue("curto demais", Regras.batimentoMuitoAlto(leituras(1 to 130, 2 to 130, 5 to 130), blocos(0)).isEmpty())
        assertTrue("120 exato nao passa de 120", Regras.batimentoMuitoAlto(leituras(1 to 120, 10 to 120, 20 to 120), blocos(0)).isEmpty())
    }

    @Test fun andandoOuLogoDepoisNaoAvisa() {
        val m = leituras(32 to 132, 45 to 134, 55 to 135)
        assertEquals(1, Regras.batimentoMuitoAlto(m, blocos(0, 0)).size)
        assertTrue(Regras.batimentoMuitoAlto(m, blocos(0, 900)).isEmpty())
        assertTrue(Regras.batimentoMuitoAlto(m, blocos(900, 0)).isEmpty())
        assertTrue(Regras.batimentoMuitoAlto(m, listOf(Bloco(min(0), 0, exercicio = true), Bloco(min(30), 0))).isEmpty())
        assertTrue("sem dado de passos nao da para saber", Regras.batimentoMuitoAlto(m, emptyList()).isEmpty())
    }

    @Test fun picoSeparadoNaoAvisa() {
        assertTrue(Regras.batimentoAlto(leituras(0 to 120, 10 to 70, 20 to 72, 28 to 120, 29 to 121), blocos(0)).isEmpty())
        assertTrue(Regras.batimentoAlto(leituras(0 to 120, 60 to 120, 120 to 120), blocos(0, 0, 0, 0, 0)).isEmpty())
    }

    @Test fun achaUmEpisodioNoMeioDeMedidasNormais() {
        val m = (0 until 60).map { Leitura(min(it), if (it in 30..45) 130.0 else 80.0) }
        assertEquals(listOf(Episodio(min(30), min(45), 130, 130, 16)), Regras.batimentoMuitoAlto(m, blocos(0, 0)))
    }

    @Test fun batimentoMuitoBaixo() {
        assertEquals(listOf(Episodio(min(0), min(11), 37, 36, 3)), Regras.batimentoMuitoBaixo(leituras(0 to 38, 5 to 36, 11 to 39)))
        assertTrue(Regras.batimentoMuitoBaixo(leituras(0 to 41, 5 to 40, 11 to 45)).isEmpty())
    }

    @Test fun oxigenioSoComRepeticao() {
        assertTrue(Regras.oxigenioBaixo(leituras(0 to 99, 10 to 92, 20 to 96, 30 to 92, 40 to 91)).isEmpty())
        assertTrue("91 isolado, como as 16:59 de 22/12", Regras.oxigenioBaixo(leituras(0 to 99, 10 to 97, 20 to 91)).isEmpty())
        assertTrue(Regras.oxigenioBaixo(leituras(0 to 90, 60 to 90, 120 to 90)).isEmpty())
        assertEquals(listOf(Episodio(min(10), min(30), 90, 89, 3)), Regras.oxigenioBaixo(leituras(30 to 89, 0 to 98, 10 to 92, 20 to 91, 40 to 97)))
        assertTrue(Regras.oxigenioBaixo(emptyList()).isEmpty())
    }

    @Test fun quedasSeparadasContamPorDia() {
        val m = leituras(0 to 91, 10 to 97, 20 to 92, 30 to 98, 40 to 90, 1440 to 92, 1450 to 97)
        assertEquals(setOf(LocalDate.of(2026, 12, 22)), Regras.diasComOxigenioBaixo(m, ZoneOffset.UTC))
    }

    private fun noites(vararg bpm: Int) = bpm.mapIndexed { i, b -> Noite(LocalDate.of(2026, 12, 1).plusDays(i.toLong()), b.toDouble()) }
    private val normais = IntArray(14) { 60 + it % 3 }

    @Test fun sonoComparaComOProprioNormal() {
        assertEquals(SonoAcelerado(LocalDate.of(2026, 12, 17), 71, 61), Regras.sonoAcelerado(noites(*normais, 70, 71, 72)))
        assertNull(Regras.sonoAcelerado(noites(*normais, 70, 65, 72)))
        assertNull("poucas noites", Regras.sonoAcelerado(noites(*normais.copyOf(13), 70, 71, 72)))
        val comFalha = noites(*normais, 70, 71, 72).toMutableList().also { it[it.lastIndex] = it.last().copy(acordou = it.last().acordou.plusDays(2)) }
        assertNull("noites nao seguidas", Regras.sonoAcelerado(comFalha))
    }
}
