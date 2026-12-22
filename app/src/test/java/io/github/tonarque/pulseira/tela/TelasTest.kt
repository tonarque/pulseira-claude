package io.github.tonarque.pulseira.tela

import android.content.ComponentName
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.tonarque.pulseira.*
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Desenha cada tela com dados inventados. Pega quebras e guarda as imagens em build/telas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w412dp-h915dp-night-xxhdpi", application = android.app.Application::class)
class TelasTest {
    @get:Rule(order = 0)
    val atividade = object : TestWatcher() {
        override fun starting(description: Description) {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val regra = createComposeRule()

    private val hoje = LocalDate.now()
    private val zero = hoje.atStartOfDay(ZoneId.systemDefault()).toInstant()
    private fun min(m: Int): Instant = zero + Duration.ofMinutes(m.toLong())

    private val estado: Estado
        get() {
            val dias = (59 downTo 0).map { i ->
                if (i in 20..22) Dia(hoje.minusDays(i.toLong())) else Dia(
                    hoje.minusDays(i.toLong()), 4000L + (i * 1777) % 6000, 48L + i % 6, 64L + i % 9, 105L + (i * 7) % 40,
                    if (i % 9 == 0) 91.0 else 94.0 + i % 3, 97.2 + (i % 5) * 0.2, 360L + (i * 37) % 150, 3100.0 + i * 20, 210.0 + i,
                )
            }
            val etapas = buildList {
                var t = 71
                listOf(1 to 25, 3 to 50, 2 to 40, 1 to 20, 2 to 60, 3 to 35, 0 to 5, 2 to 70, 1 to 35, 2 to 90, 1 to 40, 0 to 8).forEach { (tipo, m) ->
                    add(Etapa(min(t), min(t + m), listOf(TipoEtapa.ACORDADO, TipoEtapa.REM, TipoEtapa.LEVE, TipoEtapa.PROFUNDO)[tipo]))
                    t += m
                }
            }
            return Estado(
                hoje = hoje, carregando = false, dias = dias, meta = 7000,
                diaDeHoje = DiaDetalhado(
                    hoje,
                    batimentos = (40..540 step 3).map { Leitura(min(it), 58.0 + (it * 13) % 11) } + (560..1020 step 12).map { Leitura(min(it), 82.0 + (it * 7) % 34) },
                    oxigenio = (39..1020 step 10).map { Leitura(min(it), if (it == 1019) 91.0 else 96.0 + (it / 10 * 7) % 4) },
                    passosPorHora = List(24) { h -> if (h in 9..17) listOf<Long>(143, 197, 1100, 1780, 875, 352, 40, 32, 10)[h - 9] else null },
                    sono = Sono(min(71), min(71 + etapas.sumOf { it.minutos }.toInt()), etapas),
                ),
                servidor = EstadoServidor("https://exemplo.workers.dev", true, min(1020).toEpochMilli()),
                avisos = EstadoAvisos(true, min(1020).toEpochMilli(), 3, listOf(
                    Aviso(Nivel.HOJE, "Oxigênio em 90%: procure atendimento", "4 leituras seguidas em 92% ou menos. Ajuste a pulseira, fique parado e meça de novo. Se continuar, procure atendimento médico hoje.", Instant.now()),
                    Aviso(Nivel.ACOMPANHAR, "Batimentos acima de 100 com poucos passos", "Média de 114 bpm. Café, calor e estresse são causas comuns.", min(900)),
                )),
            )
        }

    private fun foto(nome: String, estado: Estado = this.estado, aba: Aba = Aba.HOJE, metrica: Metrica? = null, antes: () -> Unit = {}) {
        regra.setContent { Tema { App(estado, Acoes(), abaInicial = aba, metricaInicial = metrica) } }
        regra.waitForIdle()
        antes()
        regra.waitForIdle()
        val arquivo = File("build/telas/$nome.png").apply { parentFile!!.mkdirs() }
        arquivo.outputStream().use { regra.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun hoje() = foto("1-hoje", estado.copy(avisos = EstadoAvisos(true)))
    @Test fun hojeComAviso() = foto("2-hoje-aviso")
    @Test fun semPermissao() = foto("3-inicio", Estado(carregando = false, autorizado = false))
    @Test fun batimentos() = foto("4-batimentos", metrica = Metrica.BATIMENTOS)
    @Test fun oxigenio() = foto("5-oxigenio", metrica = Metrica.OXIGENIO)
    @Test fun sono() = foto("6-sono", metrica = Metrica.SONO)
    @Test fun passosNoMes() = foto("7-passos-mes", metrica = Metrica.PASSOS) { regra.onNodeWithText("Mês").performClick() }
    @Test fun relatorios() = foto("8-relatorios", aba = Aba.RELATORIOS)
    @Test fun avisos() = foto("9-avisos", aba = Aba.AVISOS)
    @Test fun ajustes() = foto("a-ajustes", aba = Aba.AJUSTES)
    @Test @Config(qualifiers = "pt-rBR-w412dp-h915dp-notnight-xxhdpi") fun claro() = foto("b-hoje-claro", estado.copy(avisos = EstadoAvisos(true)))

    /** Um dia só de dados, como na primeira semana de uso. */
    @Test fun quaseSemDados() = foto("c-relatorio-1-dia", estado.copy(dias = estado.dias.map { if (it.data == hoje) it else Dia(it.data) }), aba = Aba.RELATORIOS)
    @Test fun vazio() = foto("d-vazio", Estado(carregando = false))

    @Test fun pdf() {
        val arquivo = File("build/telas/relatorio.pdf").apply { parentFile!!.mkdirs() }
        Relatorio(estado.dias, estado.avisos.lista, hoje, 30).gravar(arquivo)
        assert(arquivo.length() > 0)
        Relatorio(emptyList(), emptyList(), hoje, 7).gravar(arquivo)
    }
}
