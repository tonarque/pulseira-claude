package io.github.tonarque.pulseira

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.withTranslation
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val LARGURA = 595
const val ALTURA = 842

/** Onde o relatório é desenhado. */
interface Folhas {
    fun nova(numero: Int): Canvas
    fun fechar()
}

private class FolhasPdf(private val arquivo: File) : Folhas {
    private val pdf = PdfDocument()
    private var aberta: PdfDocument.Page? = null

    override fun nova(numero: Int): Canvas {
        aberta?.let(pdf::finishPage)
        return pdf.startPage(PdfDocument.PageInfo.Builder(LARGURA, ALTURA, numero).create()).also { aberta = it }.canvas
    }

    override fun fechar() {
        aberta?.let(pdf::finishPage)
        arquivo.outputStream().use(pdf::writeTo)
        pdf.close()
    }
}

private const val MARGEM = 40f

/** Relatório em PDF, em papel A4, para levar à consulta. */
class Relatorio(private val dias: List<Dia>, private val avisos: List<Aviso>, private val ate: LocalDate, private val quantos: Int, private val perfil: Perfil = Perfil(), private val notas: List<Nota> = emptyList(), private val comidas: List<Comida> = emptyList()) {
    private val data = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val dataCurta = DateTimeFormatter.ofPattern("dd/MM")
    private lateinit var folhas: Folhas
    private lateinit var tela: Canvas
    private var numero = 0
    private var y = MARGEM

    private fun tinta(tamanho: Float, cor: Int = Color.rgb(30, 34, 40), forte: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = tamanho
        color = cor
        typeface = if (forte) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private val cinza = Color.rgb(95, 102, 112)

    fun gravar(arquivo: File) = desenhar(FolhasPdf(arquivo))

    fun desenhar(destino: Folhas) {
        folhas = destino
        val inicio = ate.minusDays(quantos - 1L)
        val periodo = dias.filter { it.data in inicio..ate }
        novaPagina()
        texto("Relatório da pulseira", tinta(22f, forte = true))
        texto("${inicio.format(data)} a ${ate.format(data)}", tinta(12f, cinza))
        y += 6
        texto("Medidas de pulseira de pulso, sujeitas a erro e sem valor de diagnóstico. Dias sem medida ficam fora das médias.", tinta(10f, cinza))
        y += 14

        if (perfil.completo) {
            texto("${perfil.idade(ate.year)} anos  ·  ${perfil.sexo.nome}  ·  ${perfil.altura} cm  ·  ${Resumo.decimal(perfil.peso ?: 0.0)} kg", tinta(11f))
            if (perfil.condicoes.isNotEmpty()) texto("Condições informadas: ${perfil.condicoes.joinToString { it.nome }}", tinta(11f))
            if (perfil.remedios.isNotBlank()) texto("Remédios informados: ${perfil.remedios}", tinta(11f))
            y += 14
        }

        for (m in Metrica.entries) {
            val c = Analise.comparar(dias, m, ate, quantos)
            espaco(150f)
            texto(m.nome, tinta(14f, forte = true))
            val media = c.media
            if (media == null) {
                texto("Sem dados neste período", tinta(11f, cinza))
            } else {
                val partes = buildList {
                    add("Média ${m.comUnidade(media)}")
                    c.menor?.let { add("menor ${m.comUnidade(it)}") }
                    c.maior?.let { add("maior ${m.comUnidade(it)}") }
                    add("${c.diasComDados} de $quantos dias com medida")
                }
                texto(partes.joinToString("  ·  "), tinta(11f))
                texto(Analise.frase(m, c, quantos), tinta(10f, cinza))
                y += 6
                grafico(m, inicio)
            }
            y += 14
        }

        val doPeriodo = avisos.filter { it.nivel.medico && it.quando.atZone(ZoneId.systemDefault()).toLocalDate() in inicio..ate }
        espaco(60f)
        texto("Avisos do app no período", tinta(14f, forte = true))
        if (doPeriodo.isEmpty()) texto("Nenhum aviso registrado. Isso não descarta problemas de saúde.", tinta(11f, cinza))
        doPeriodo.forEach {
            espaco(30f)
            texto("${it.quando.atZone(ZoneId.systemDefault()).format(dataCurta)}  ${it.titulo}", tinta(11f))
        }
        y += 14

        val sintomas = notas.filter { (it.tipo.grupo == Grupo.SINTOMA || it.tipo == TipoNota.TEXTO) && it.inicio.dia() in inicio..ate }
        if (sintomas.isNotEmpty()) {
            espaco(60f)
            texto("Sintomas e anotações", tinta(14f, forte = true))
            val hora = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.systemDefault())
            sintomas.sortedBy { it.inicio }.takeLast(40).forEach { n -> texto(listOf(hora.format(n.inicio), n.tipo.nome, n.resumo, n.texto).filter { it.isNotEmpty() }.joinToString("  ·  "), tinta(10f)) }
            y += 14
        }
        val diasDeComida = comidas.filter { it.quando.dia() in inicio..ate }.groupBy { it.quando.dia() }.values.map { l -> l.fold(Nutrientes()) { s, c -> s + c.nutrientes } }
        if (diasDeComida.isNotEmpty() && Condicao.TRANSTORNO !in perfil.condicoes) {
            espaco(60f)
            texto("Alimentação anotada", tinta(14f, forte = true))
            texto("Média de ${Resumo.numero(diasDeComida.map { it.kcal }.average())} kcal, ${Resumo.numero(diasDeComida.map { it.proteina }.average())} g de proteína e ${Resumo.numero(diasDeComida.map { it.fibra }.average())} g de fibras, em ${diasDeComida.size} dias com anotação. Pode faltar comida não anotada.", tinta(10f))
            y += 14
        }

        espaco(60f)
        texto("Dia a dia", tinta(14f, forte = true))
        val colunas = listOf("Dia" to 0f, "Passos" to 70f, "Batimentos mín/méd/máx" to 150f, "Oxigênio mín/méd" to 310f, "Sono" to 430f)
        linha(colunas.map { it.first }, colunas.map { it.second }, tinta(9.5f, cinza, forte = true))
        periodo.filter { it.temDados }.forEach { d ->
            espaco(16f)
            linha(
                listOf(
                    d.data.format(dataCurta),
                    d.passos?.let { Resumo.numero(it.toDouble()) } ?: "–",
                    if (d.bpmMedio != null) "${d.bpmMin} / ${d.bpmMedio} / ${d.bpmMax}" else "–",
                    if (d.oxigenioMin != null && d.oxigenioMedio != null) "${Resumo.numero(d.oxigenioMin)}% / ${Resumo.decimal(d.oxigenioMedio)}%" else "–",
                    d.sonoMinutos?.let(Resumo::duracao) ?: "–",
                ),
                colunas.map { it.second }, tinta(10f),
            )
        }
        folhas.fechar()
    }

    private fun novaPagina() {
        numero++
        tela = folhas.nova(numero)
        y = MARGEM
        tela.drawText("Pulseira Claude  ·  página $numero", MARGEM, ALTURA - 20f, tinta(9f, cinza))
    }

    private fun espaco(preciso: Float) {
        if (y + preciso > ALTURA - MARGEM) novaPagina()
    }

    private fun texto(t: String, p: TextPaint) {
        val bloco = StaticLayout.Builder.obtain(t, 0, t.length, p, (LARGURA - 2 * MARGEM).toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
        espaco(bloco.height.toFloat())
        tela.withTranslation(MARGEM, y) { bloco.draw(this) }
        y += bloco.height + 2
    }

    private fun linha(valores: List<String>, posicoes: List<Float>, p: Paint) {
        y += 13
        valores.zip(posicoes).forEach { (v, x) -> tela.drawText(v, MARGEM + x, y, p) }
        y += 3
    }

    private fun grafico(m: Metrica, inicio: LocalDate) {
        val porDia = dias.associateBy { it.data }
        val valores = List(quantos) { porDia[inicio.plusDays(it.toLong())]?.let(m.valor) }
        val existentes = valores.filterNotNull()
        val altura = 62f
        val largura = LARGURA - 2 * MARGEM - 40
        // Oxigenio e batimentos nao partem do zero, por isso a escala aparece ao lado.
        val piso = when (m) {
            Metrica.OXIGENIO -> minOf(90.0, existentes.min() - 1)
            Metrica.BATIMENTOS -> minOf(40.0, existentes.min() - 5)
            else -> 0.0
        }
        val teto = if (m == Metrica.OXIGENIO) 100.0 else existentes.max() * 1.1
        val barra = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 125, 135) }
        val passo = largura / quantos
        tela.drawLine(MARGEM, y + altura, MARGEM + largura, y + altura, Paint().apply { color = Color.LTGRAY })
        valores.forEachIndexed { i, v ->
            if (v != null) {
                val h = ((v - piso) / (teto - piso)).toFloat().coerceIn(0.02f, 1f) * altura
                val x = MARGEM + i * passo
                tela.drawRoundRect(x + passo * 0.2f, y + altura - h, x + passo * 0.8f, y + altura, 2f, 2f, barra)
            }
        }
        val rotulo = tinta(8.5f, cinza)
        tela.drawText(m.formatar(teto), MARGEM + largura + 5, y + 7, rotulo)
        tela.drawText(m.formatar(piso), MARGEM + largura + 5, y + altura, rotulo)
        tela.drawText(inicio.format(dataCurta), MARGEM, y + altura + 11, rotulo)
        val fim = ate.format(dataCurta)
        tela.drawText(fim, MARGEM + largura - rotulo.measureText(fim), y + altura + 11, rotulo)
        y += altura + 16
    }
}
