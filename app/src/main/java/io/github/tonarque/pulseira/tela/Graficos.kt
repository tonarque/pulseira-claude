package io.github.tonarque.pulseira.tela

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.Leitura
import io.github.tonarque.pulseira.Sono
import io.github.tonarque.pulseira.TipoEtapa
import java.time.Duration
import java.time.Instant

/** Largura fixa da escala, para os rótulos de baixo ficarem alinhados com as barras. */
private val EIXO = 52.dp

/** Vai de 0 a 1 quando os dados mudam. Respeita quem desligou as animações no Android. */
@Composable
fun entrada(chave: Any?, duracao: Int = 900): Float {
    val a = remember(chave) { Animatable(0f) }
    LaunchedEffect(chave) { a.animateTo(1f, tween(duracao, easing = FastOutSlowInEasing)) }
    return a.value
}

/** Uma barra, de [de] até [ate]. Nula quando não há dado. */
data class Barra(val de: Double, val ate: Double, val meio: Double? = null)

data class Escala(val piso: Double, val teto: Double) {
    fun fracao(v: Double) = ((v - piso) / (teto - piso)).toFloat().coerceIn(0f, 1f)
}

@Composable
fun Anel(fracao: Float, cor: Color, espessura: Dp, modifier: Modifier = Modifier, animar: Boolean = true, conteudo: @Composable () -> Unit) {
    // Sai do valor anterior, e nao do zero, quando a pessoa acrescenta algo.
    val atual = remember { Animatable(0f) }
    LaunchedEffect(fracao) { atual.animateTo(fracao.coerceIn(0f, 1f), tween(1100, easing = FastOutSlowInEasing)) }
    val avanco = if (animar) atual.value else fracao.coerceIn(0f, 1f)
    val trilho = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier, Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val e = espessura.toPx()
            val tamanho = Size(size.width - e, size.height - e)
            val canto = Offset(e / 2, e / 2)
            drawArc(trilho, 0f, 360f, false, canto, tamanho, style = Stroke(e))
            if (avanco > 0f) drawArc(cor, -90f, 360f * avanco, false, canto, tamanho, style = Stroke(e, cap = StrokeCap.Round))
        }
        conteudo()
    }
}

/** Linha pequena dos cartões. Corta onde faltam medidas. */
@Composable
fun Miniatura(leituras: List<Leitura>, cor: Color, modifier: Modifier = Modifier) {
    val avanco = entrada(leituras)
    Canvas(modifier) {
        if (leituras.size < 2) return@Canvas
        val menor = leituras.minOf { it.valor }
        val escala = Escala(menor - 1, maxOf(leituras.maxOf { it.valor }, menor + 1) + 1)
        clipRect(right = size.width * avanco) {
            drawPath(trilha(leituras, leituras.first().quando, leituras.last().quando, escala, size), cor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private val FALHA = Duration.ofMinutes(45)

private fun trilha(l: List<Leitura>, inicio: Instant, fim: Instant, escala: Escala, area: Size): Path {
    val total = Duration.between(inicio, fim).toMillis().coerceAtLeast(1)
    return Path().apply {
        var antes: Leitura? = null
        for (m in l) {
            val x = Duration.between(inicio, m.quando).toMillis().toFloat() / total * area.width
            val y = area.height * (1 - escala.fracao(m.valor))
            if (antes == null || Duration.between(antes.quando, m.quando) > FALHA) moveTo(x, y) else lineTo(x, y)
            antes = m
        }
    }
}

/** Separa onde a pulseira ficou sem medir. */
private fun trechos(l: List<Leitura>): List<List<Leitura>> {
    val partes = mutableListOf<MutableList<Leitura>>()
    for (m in l) {
        val ultimo = partes.lastOrNull()
        if (ultimo != null && Duration.between(ultimo.last().quando, m.quando) <= FALHA) ultimo += m else partes += mutableListOf(m)
    }
    return partes
}

/** Barras animadas. Toque em uma para ver o valor. */
@Composable
fun GraficoBarras(
    barras: List<Barra?>,
    escala: Escala,
    cor: Color,
    rotulos: List<String>,
    descricao: String,
    detalhe: (Int) -> String,
    eixo: (Double) -> String,
    modifier: Modifier = Modifier,
    referencia: Double? = null,
) {
    val avanco = entrada(barras)
    var escolhida by remember(barras) { mutableStateOf<Int?>(null) }
    val fraco = MaterialTheme.colorScheme.outlineVariant
    val forte = MaterialTheme.colorScheme.onSurface
    Column(modifier) {
        Text(
            escolhida?.let(detalhe) ?: "Toque em uma barra para ver o valor",
            style = MaterialTheme.typography.labelLarge,
            color = if (escolhida == null) MaterialTheme.colorScheme.onSurfaceVariant else forte,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        ComEixo(escala, eixo) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = descricao }.pointerInput(barras) {
                    detectTapGestures { p -> escolhida = (p.x / size.width * barras.size).toInt().coerceIn(barras.indices).takeIf { barras[it] != null } }
                }
            ) {
                linhasDeFundo(fraco)
                val passo = size.width / barras.size
                val largura = (passo * 0.62f).coerceAtMost(26.dp.toPx())
                barras.forEachIndexed { i, b ->
                    if (b == null) return@forEachIndexed
                    // Cada barra comeca um pouco depois da anterior.
                    val meu = ((avanco * 1.6f) - 0.6f * i / barras.size).coerceIn(0f, 1f)
                    val base = size.height * (1 - escala.fracao(b.de))
                    val topo = base - (base - size.height * (1 - escala.fracao(b.ate))).coerceAtLeast(largura.coerceAtMost(3.dp.toPx())) * meu
                    val x = passo * i + (passo - largura) / 2
                    val apagada = escolhida != null && escolhida != i
                    drawRoundRect(cor.copy(alpha = if (apagada) 0.35f else 1f), Offset(x, topo), Size(largura, base - topo), CornerRadius(largura / 2.5f))
                    if (b.meio != null && meu > 0.9f) drawCircle(forte, 2.5.dp.toPx(), Offset(x + largura / 2, size.height * (1 - escala.fracao(b.meio))))
                }
                if (referencia != null) {
                    val y = size.height * (1 - escala.fracao(referencia))
                    drawLine(forte.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
                }
            }
        }
        Rotulos(rotulos, centrados = rotulos.size == barras.size)
    }
}

/** Medidas ao longo do dia, com a área preenchida. Corta onde a pulseira não mediu. */
@Composable
fun GraficoDoDia(leituras: List<Leitura>, inicio: Instant, escala: Escala, cor: Color, descricao: String, eixo: (Double) -> String, modifier: Modifier = Modifier, pontos: Boolean = false, referencia: Double? = null) {
    val avanco = entrada(leituras, 1300)
    val fraco = MaterialTheme.colorScheme.outlineVariant
    val forte = MaterialTheme.colorScheme.onSurface
    Column(modifier) {
        ComEixo(escala, eixo) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = descricao }) {
                linhasDeFundo(fraco)
                val fim = inicio + Duration.ofDays(1)
                clipRect(right = size.width * avanco) {
                    if (!pontos) trechos(leituras).filter { it.size > 1 }.forEach { t ->
                        val x0 = Duration.between(inicio, t.first().quando).toMillis() / 86_400_000f * size.width
                        val x1 = Duration.between(inicio, t.last().quando).toMillis() / 86_400_000f * size.width
                        val area = trilha(t, inicio, fim, escala, size).apply {
                            lineTo(x1, size.height)
                            lineTo(x0, size.height)
                            close()
                        }
                        drawPath(area, Brush.verticalGradient(listOf(cor.copy(alpha = 0.35f), cor.copy(alpha = 0.02f))))
                    }
                    if (!pontos) drawPath(trilha(leituras, inicio, fim, escala, size), cor, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    leituras.forEachIndexed { i, m ->
                        val x = Duration.between(inicio, m.quando).toMillis() / 86_400_000f * size.width
                        val y = size.height * (1 - escala.fracao(m.valor))
                        if (pontos) {
                            drawCircle(cor, 2.6.dp.toPx(), Offset(x, y))
                        } else {
                            // Medida sem vizinhas proximas nao vira linha, entao aparece como ponto.
                            val longeAntes = i == 0 || Duration.between(leituras[i - 1].quando, m.quando) > FALHA
                            val longeDepois = i == leituras.lastIndex || Duration.between(m.quando, leituras[i + 1].quando) > FALHA
                            if (longeAntes && longeDepois) drawCircle(cor, 2.6.dp.toPx(), Offset(x, y))
                        }
                    }
                }
                if (referencia != null) {
                    val y = size.height * (1 - escala.fracao(referencia))
                    drawLine(forte.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
                }
            }
        }
        Rotulos(listOf("0h", "6h", "12h", "18h", "24h"))
    }
}

/** Etapas do sono, uma faixa para cada tipo. */
@Composable
fun GraficoSono(sono: Sono, descricao: String, modifier: Modifier = Modifier) {
    val avanco = entrada(sono, 1200)
    val cores = TipoEtapa.entries.associateWith { it.cor }
    val fraco = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().semantics { contentDescription = descricao }) {
        val total = Duration.between(sono.inicio, sono.fim).toMillis().coerceAtLeast(1).toFloat()
        val faixa = size.height / TipoEtapa.entries.size
        TipoEtapa.entries.forEachIndexed { i, _ -> drawLine(fraco, Offset(0f, faixa * (i + 0.5f)), Offset(size.width, faixa * (i + 0.5f)), 1.dp.toPx()) }
        clipRect(right = size.width * avanco) {
            sono.etapas.forEach { e ->
                val x0 = Duration.between(sono.inicio, e.inicio).toMillis() / total * size.width
                val x1 = Duration.between(sono.inicio, e.fim).toMillis() / total * size.width
                drawRoundRect(cores.getValue(e.tipo), Offset(x0, faixa * (e.tipo.ordinal + 0.18f)), Size((x1 - x0).coerceAtLeast(2f), faixa * 0.64f), CornerRadius(4.dp.toPx()))
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.linhasDeFundo(cor: Color) {
    for (i in 0..2) drawLine(cor, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1.dp.toPx())
}

@Composable
private fun ComEixo(escala: Escala, eixo: (Double) -> String, grafico: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(180.dp)) {
        Box(Modifier.weight(1f)) { grafico() }
        Column(Modifier.width(EIXO).height(180.dp).padding(start = 8.dp), Arrangement.SpaceBetween) {
            listOf(escala.teto, (escala.teto + escala.piso) / 2, escala.piso).forEach {
                Text(eixo(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Rotulos(rotulos: List<String>, centrados: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = EIXO), if (centrados) Arrangement.Start else Arrangement.SpaceBetween) {
        rotulos.forEach {
            Text(
                it, if (centrados) Modifier.weight(1f) else Modifier, textAlign = if (centrados) TextAlign.Center else TextAlign.Start,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
    }
}
