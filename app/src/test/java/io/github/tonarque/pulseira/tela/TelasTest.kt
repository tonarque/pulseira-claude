package io.github.tonarque.pulseira.tela

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
    val regra = createAndroidComposeRule<ComponentActivity>()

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
                perfil = Perfil(1996, Sexo.MASCULINO, 175, 82.0, Rotina.LEVE, setOf(Condicao.PRESSAO), "losartana 50 mg", Objetivo.PERDER),
                notas = listOf(
                    Nota("1", TipoNota.TREINO, min(1020), 45), Nota("2", TipoNota.CAFE, min(900)), Nota("3", TipoNota.TONTURA, min(850), 2, "ao levantar"),
                    Nota("4", TipoNota.CAMINHADA, min(-600), 30),
                ),
                comidas = (0..9).flatMap { d ->
                    fun c(i: Int, n: String, cat: String, r: Refeicao, g: Int, k: Double, p: Double, f: Double) = Comida("$d-$i", n, cat, r, min(500 + i * 100 - d * 1440), g, Nutrientes(k, p, 20.0, 5.0, f), i)
                    listOf(
                        c(1, "Pão, trigo, francês", "Cereais e derivados", Refeicao.CAFE, 50, 150.0, 4.0, 1.2), c(2, "Banana, prata, crua", "Frutas e derivados", Refeicao.CAFE, 90, 88.0, 1.2, 1.8),
                        c(3, "Arroz, tipo 1, cozido", "Cereais e derivados", Refeicao.ALMOCO, 150, 192.0, 3.8, 2.4), c(4, "Feijão, carioca, cozido", "Leguminosas e derivados", Refeicao.ALMOCO, 100, 76.0, 4.8, 8.5),
                        c(5, "Frango, peito, sem pele, grelhado", "Carnes e derivados", Refeicao.JANTAR, 120, 191.0, 38.0, 0.0),
                    )
                },
                aguas = List(4) { Agua("$it", min(600 + it * 60), 200) },
                servidor = EstadoServidor("https://exemplo.workers.dev", true, min(1020).toEpochMilli()),
                avisos = EstadoAvisos(true, min(1020).toEpochMilli(), 3, listOf(
                    Aviso(Nivel.HOJE, "Oxigênio em 90%: procure atendimento", "4 leituras seguidas em 92% ou menos. Ajuste a pulseira, fique parado e meça de novo. Se continuar, procure atendimento médico hoje.", Instant.now()),
                    Aviso(Nivel.ACOMPANHAR, "Batimentos acima de 100 com poucos passos", "Média de 114 bpm. Café, calor e estresse são causas comuns.", min(900)),
                )),
            )
        }

    private fun foto(nome: String, estado: Estado = this.estado, aba: Aba = Aba.HOJE, metrica: Metrica? = null, extra: Extra? = null, antes: () -> Unit = {}) {
        regra.setContent { Tema { App(estado, Acoes(), abaInicial = aba, metricaInicial = metrica, extraInicial = extra) } }
        regra.waitForIdle()
        antes()
        regra.waitForIdle()
        val tela = regra.activity.window.decorView
        regra.runOnUiThread { guardar(nome, tela.width, tela.height, tela::draw) }
    }

    private fun guardar(nome: String, largura: Int, altura: Int, desenhar: (Canvas) -> Unit) {
        val imagem = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888)
        desenhar(Canvas(imagem))
        File("build/telas/$nome.png").apply { parentFile!!.mkdirs() }.outputStream().use { imagem.compress(Bitmap.CompressFormat.PNG, 100, it) }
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
    @Test fun ajustes() = foto("a-ajustes", extra = Extra.AJUSTES)
    @Test fun diario() = foto("g-diario", aba = Aba.DIARIO)
    @Test fun comida() = foto("h-comida", aba = Aba.COMIDA)
    @Test fun comidaFim() = foto("i-comida-plano", aba = Aba.COMIDA) { regra.onNodeWithText("Estimativas para adultos", substring = true).performScrollTo() }
    @Test fun comidaSemCalorias() = foto("j-comida-sem-calorias", estado.copy(perfil = estado.perfil.copy(condicoes = setOf(Condicao.TRANSTORNO))), aba = Aba.COMIDA)
    @Test fun perfil1() = peca("k-perfil-1") { TelaPerfil(Perfil(), hoje.year, {}, {}) }
    @Test fun perfil2() = peca("k-perfil-2") { TelaPerfil(Perfil(), hoje.year, {}, {}, paginaInicial = 1) }
    @Test fun perfil4() = peca("k-perfil-4") { TelaPerfil(estado.perfil.copy(limitesDoMedico = Limites()), hoje.year, {}, {}, paginaInicial = 3) }
    @Test fun notaDeTreino() = peca("l-nota-treino") { FolhaNota(TipoNota.TREINO, hoje, hoje, {}) {} }
    @Test fun notaUrgente() = peca("l-nota-urgente") { FolhaNota(TipoNota.DOR_NO_PEITO, hoje, hoje, {}) {} }
    @Test fun porcao() = peca("l-porcao") { FolhaPorcao(Alimento(3, "Arroz, tipo 1, cozido", "Cereais e derivados", 128.0, 2.5, 28.1, 0.2, 1.6), false) {} }
    @Test fun busca() = peca("l-busca") {
        val tabela = File("src/main/assets/alimentos.tsv").useLines { Alimentos(it) }
        TelaComida(estado, Acoes(buscarAlimento = { tabela.buscar(it) }), {}, buscaInicial = "feijao")
    }

    private fun peca(nome: String, conteudo: @androidx.compose.runtime.Composable () -> Unit) {
        regra.setContent { Tema { androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) { conteudo() } } }
        regra.waitForIdle()
        val tela = regra.activity.window.decorView
        regra.runOnUiThread { guardar(nome, tela.width, tela.height, tela::draw) }
    }

    /** Os widgets são layouts comuns, então dá para montar e desenhar aqui. */
    @Test fun widgets() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        Vitrine(app).guardar(estado.dias.last(), estado.diaDeHoje!!)
        GuardaPerfil(app).gravar(estado.perfil)
        Caderno(app).use { c ->
            val agora = Instant.now()
            c.gravar(Comida("1", "Arroz", "Cereais e derivados", Refeicao.ALMOCO, agora, 150, Nutrientes(920.0, 30.0)))
            c.gravar(Comida("2", "Banana", "Frutas e derivados", Refeicao.CAFE, agora, 120, Nutrientes(110.0)))
            c.gravar(Agua("1", agora, 600))
            c.gravar(Nota("1", TipoNota.CAFE, agora))
            org.junit.Assert.assertEquals(listOf(120, 150), c.comidas(agora.minusSeconds(60)).map { it.gramas }.sorted())
            org.junit.Assert.assertEquals(1, c.notas(agora.minusSeconds(60)).size)
            c.apagarNota("1")
            org.junit.Assert.assertEquals(0, c.notas(agora.minusSeconds(60)).size)
        }
        val densidade = app.resources.displayMetrics.density
        regra.runOnUiThread {
            listOf("m-widget-saude" to (WidgetSaude.vista(app) to 84), "m-widget-comida" to (WidgetComida.vista(app) to 150)).forEach { (nome, par) ->
                val v = par.first.apply(regra.activity, android.widget.FrameLayout(regra.activity))
                val (l, a) = (340 * densidade).toInt() to (par.second * densidade).toInt()
                v.measure(android.view.View.MeasureSpec.makeMeasureSpec(l, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(a, android.view.View.MeasureSpec.EXACTLY))
                v.layout(0, 0, l, a)
                guardar(nome, l, a, v::draw)
            }
        }
    }
    @Test @Config(qualifiers = "pt-rBR-w412dp-h915dp-notnight-xxhdpi") fun claro() = foto("b-hoje-claro", estado.copy(avisos = EstadoAvisos(true)))

    /** Um dia só de dados, como na primeira semana de uso. */
    @Test fun quaseSemDados() = foto("c-relatorio-1-dia", estado.copy(dias = estado.dias.map { if (it.data == hoje) it else Dia(it.data) }), aba = Aba.RELATORIOS)
    @Test fun vazio() = foto("d-vazio", Estado(carregando = false))

    /** O Robolectric não cria PDF, então as mesmas páginas são desenhadas em imagens. */
    private inner class FolhasImagem(private val nome: String) : Folhas {
        private val paginas = mutableListOf<Bitmap>()
        override fun nova(numero: Int) = Canvas(Bitmap.createBitmap(LARGURA, ALTURA, Bitmap.Config.ARGB_8888).also { paginas += it }).apply { drawColor(Color.WHITE) }
        override fun fechar() = paginas.forEachIndexed { i, p -> guardar("$nome-${i + 1}", LARGURA, ALTURA) { it.drawBitmap(p, 0f, 0f, null) } }
    }

    @Test fun relatorioParaOMedico() {
        Relatorio(estado.dias, estado.avisos.lista, hoje, 30, estado.perfil, estado.notas, estado.comidas).desenhar(FolhasImagem("e-pdf"))
        Relatorio(emptyList(), emptyList(), hoje, 7).desenhar(FolhasImagem("f-pdf-vazio"))
    }
}
