package io.github.tonarque.pulseira

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnaliseTest {
    private val hoje = LocalDate.of(2026, 12, 22)
    private fun dias(vararg passos: Long?) = passos.mapIndexed { i, p -> Dia(hoje.minusDays((passos.size - 1 - i).toLong()), passos = p) }

    @Test fun comparaComOPeriodoAnterior() {
        val c = Analise.comparar(dias(1000, 2000, 3000, 4000, 5000, 6000), Metrica.PASSOS, hoje, 3)
        assertEquals(5000.0, c.media!!, 0.0)
        assertEquals(2000.0, c.anterior!!, 0.0)
        assertEquals("3.000 passos a mais que nos 3 dias anteriores", Analise.frase(Metrica.PASSOS, c, 3))
    }

    @Test fun diaSemDadoNaoEntraNaMedia() {
        val c = Analise.comparar(dias(null, null, null, 4000, null, 6000), Metrica.PASSOS, hoje, 3)
        assertEquals(5000.0, c.media!!, 0.0)
        assertEquals(2, c.diasComDados)
        assertNull(c.anterior)
        assertEquals("Ainda não há dias suficientes para comparar", Analise.frase(Metrica.PASSOS, c, 3))
    }

    @Test fun semNada() {
        val c = Analise.comparar(emptyList(), Metrica.SONO, hoje, 7)
        assertNull(c.media)
        assertEquals("Sem dados neste período", Analise.frase(Metrica.SONO, c, 7))
    }
}
