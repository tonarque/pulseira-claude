package io.github.tonarque.pulseira

import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvisosTest {
    private val agora = Instant.parse("2026-12-22T20:00:00Z")
    private fun ha(dias: Int, min: Int) = agora - Duration.ofDays(dias.toLong()) - Duration.ofMinutes(min.toLong())
    private fun serie(dias: Int, valor: Double) = listOf(100, 85, 70).map { Leitura(ha(dias, it), valor) }
    private val blocos = generateSequence(ha(7, 0)) { it + Regras.BLOCO }.takeWhile { it < agora }.map { Bloco(it, 0) }.toList()
    private fun avaliar(bpm: List<Leitura> = emptyList(), oxigenio: List<Leitura> = emptyList()) =
        Avisos.avaliar(bpm, blocos, oxigenio, emptyList(), agora, ZoneOffset.UTC).map { it.assunto to it.aviso.nivel }

    @Test fun nadaQuandoTudoNormal() = assertTrue(avaliar(serie(0, 70.0), serie(0, 98.0)).isEmpty())

    @Test fun urgenteSoSeForDoUltimoDia() {
        assertEquals(listOf("oxigenio" to Nivel.HOJE), avaliar(oxigenio = serie(0, 90.0)))
        assertTrue(avaliar(oxigenio = serie(2, 90.0)).isEmpty())
        assertEquals(listOf("muito_baixo" to Nivel.HOJE), avaliar(serie(0, 35.0)))
    }

    @Test fun repetidoEmTresDiasPedeConsulta() {
        assertEquals(listOf("alto" to Nivel.ACOMPANHAR), avaliar(serie(1, 110.0) + serie(0, 110.0)))
        assertEquals(listOf("alto_repetido" to Nivel.CONSULTA), avaliar(serie(3, 110.0) + serie(1, 110.0) + serie(0, 110.0)))
        assertEquals(listOf("oxigenio_repetido" to Nivel.CONSULTA), avaliar(oxigenio = serie(4, 91.0) + serie(3, 91.0) + serie(2, 91.0)))
    }

    @Test fun treinoComoExercicioNaoAvisa() {
        val treino = blocos.map { it.copy(exercicio = true) }
        assertTrue(Avisos.avaliar(serie(0, 150.0), treino, emptyList(), emptyList(), agora, ZoneOffset.UTC).isEmpty())
    }

    @Test fun limiteDoMedicoVale() {
        fun com(l: Limites) = Avisos.avaliar(emptyList(), blocos, serie(0, 90.0), emptyList(), agora, ZoneOffset.UTC, l).size
        assertEquals(1, com(Limites()))
        assertEquals(0, com(Limites(oxigenio = 88)))
    }

    @Test fun avisaQuandoAPulseiraPara() {
        fun em(hora: String, ultima: String?) = Avisos.pulseiraCalada(ultima?.let(Instant::parse), Instant.parse(hora), ZoneOffset.UTC)
        assertEquals("Sem dados da pulseira há 7 horas", em("2026-12-22T20:00:00Z", "2026-12-22T12:30:00Z")?.aviso?.titulo)
        assertEquals(null, em("2026-12-22T20:00:00Z", "2026-12-22T15:00:00Z"))
        assertEquals("de madrugada espera", null, em("2026-12-22T03:00:00Z", "2026-12-21T12:00:00Z"))
        assertEquals("nunca teve dado", null, em("2026-12-22T20:00:00Z", null))
    }
}
