package io.github.tonarque.pulseira

import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EnvioTest {
    private fun registro(id: String, quantas: Int) =
        Registro(id, "batimentos", "pulseira", -180, List(quantas) { Amostra(it.toLong(), it.toLong(), 60.0 + it) })

    @Test fun enderecoAceitaSoHttps() {
        assertEquals("https://p.exemplo.workers.dev", Envio.endereco(" https://P.exemplo.workers.dev/mcp "))
        assertEquals("https://p.exemplo.workers.dev", Envio.endereco("p.exemplo.workers.dev"))
        listOf("http://p.exemplo.dev", "https://x@p.exemplo.dev", "ftp://p.exemplo.dev", "", "oi", "https://").forEach { assertNull(it, Envio.endereco(it)) }
    }

    @Test fun reduzPorMediaSemPassarDoLimite() {
        val r = Envio.reduzir(registro("a", 5).amostras, max = 2)
        assertEquals(listOf(Amostra(0, 2, 61.0), Amostra(3, 4, 63.5)), r)
        assertEquals(500, Envio.reduzir(registro("a", 3600).amostras).size.coerceAtLeast(500))
        assertEquals(5, Envio.reduzir(registro("a", 5).amostras).size)
    }

    @Test fun lotesNaoSeparamUmRegistro() {
        val lotes = Envio.lotes(listOf(registro("a", 3), registro("b", 3), registro("c", 0), registro("d", 9)), max = 5)
        assertEquals(listOf(listOf("a"), listOf("b", "c"), listOf("d")), lotes.map { l -> l.map { it.registro } })
        assertEquals(emptyList<List<Registro>>(), Envio.lotes(emptyList()))
    }

    @Test fun jsonNoFormatoDoServidor() {
        val j = JSONObject(Envio.json(listOf(registro("a", 1)), listOf(Dia(LocalDate.of(2026, 12, 21), passos = 10)), listOf("x")))
        val r = j.getJSONArray("registros").getJSONObject(0)
        assertEquals("batimentos", r.getString("tipo"))
        assertEquals(-180, r.getInt("desvio"))
        assertEquals(60.0, r.getJSONArray("amostras").getJSONArray(0).getDouble(2), 0.0)
        val d = j.getJSONArray("dias").getJSONObject(0)
        assertEquals("2026-12-21", d.getString("data"))
        assertEquals(10, d.getInt("passos"))
        assertFalse(d.has("bpm_min"))
        assertEquals("x", j.getJSONArray("apagados").getString(0))
    }
}
