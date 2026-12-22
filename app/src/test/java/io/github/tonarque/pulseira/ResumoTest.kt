package io.github.tonarque.pulseira

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ResumoTest {
    private val data = LocalDate.of(2026, 12, 21)

    @Test fun diaSemDadosNaoViraZero() = assertEquals("21/12/2026: sem dados", Resumo.dia(Dia(data)))

    @Test fun zeroPassosAparece() = assertEquals("21/12/2026: passos 0", Resumo.dia(Dia(data, passos = 0)))

    @Test fun diaCompleto() = assertEquals(
        "21/12/2026: passos 8.432; batimentos 52/71/140 bpm (mín/média/máx); " +
            "oxigênio 94% mín, 96,5% média; sono 7h05",
        Resumo.dia(Dia(data, 8432, 52, 71, 140, 94.0, 96.5, 425)),
    )
}
