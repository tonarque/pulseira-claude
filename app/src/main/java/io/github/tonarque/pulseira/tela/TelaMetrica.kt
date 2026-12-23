package io.github.tonarque.pulseira.tela

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.Analise
import io.github.tonarque.pulseira.Dia
import io.github.tonarque.pulseira.DiaDetalhado
import io.github.tonarque.pulseira.Estado
import io.github.tonarque.pulseira.Limites
import io.github.tonarque.pulseira.Metrica
import io.github.tonarque.pulseira.R
import io.github.tonarque.pulseira.Resumo
import io.github.tonarque.pulseira.TipoEtapa
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

private val EXPLICACAO = mapOf(
    Metrica.PASSOS to "Celular e pulseira contam juntos, sem somar em dobro. A meta é sua escolha, em Ajustes.",
    Metrica.BATIMENTOS to "Em repouso, o comum para adultos é de 60 a 100 bpm. Dormindo ou em pessoas treinadas, pode ser menos. Caminhar, café, calor e estresse aumentam.",
    Metrica.OXIGENIO to "O comum é de 95% a 100%. A linha tracejada marca 92%. Uma leitura baixa isolada costuma ser pulseira frouxa, frio ou braço apertado.",
    Metrica.SONO to "Conta no dia em que você acordou. As etapas são estimativas da pulseira, não um exame de sono.",
)

@Composable
fun TelaMetrica(m: Metrica, estado: Estado, acoes: Acoes, voltar: () -> Unit) {
    var periodo by rememberSaveable { mutableStateOf(1) }
    // Quantos periodos para tras a pessoa esta olhando.
    var atras by rememberSaveable(periodo) { mutableStateOf(0) }
    val fim = estado.hoje.minusDays(atras.toLong() * periodo)
    val primeiro = estado.dias.firstOrNull()?.data ?: estado.hoje
    Tela(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(voltar) { Icon(painterResource(R.drawable.ic_voltar), "Voltar") }
            Text(m.nome, style = MaterialTheme.typography.headlineSmall)
        }
        Escolhas(listOf("Dia" to 1, "Semana" to 7, "Mês" to 30), periodo) { periodo = it }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton({ atras++ }, enabled = fim.minusDays(periodo.toLong()) >= primeiro) { Icon(painterResource(R.drawable.ic_voltar), "Período anterior") }
            Text(nomeDoPeriodo(fim, periodo, estado.hoje), style = MaterialTheme.typography.titleMedium)
            IconButton({ atras-- }, enabled = atras > 0) { Icon(painterResource(R.drawable.ic_avancar), "Próximo período") }
        }
        if (periodo == 1) {
            val detalhe by produceState(estado.diaDeHoje.takeIf { atras == 0 }, fim, estado.diaDeHoje) {
                value = if (atras == 0) estado.diaDeHoje else acoes.detalhes(fim)
            }
            UmDia(m, estado.dias.firstOrNull { it.data == fim } ?: Dia(fim), detalhe?.takeIf { it.data == fim } ?: DiaDetalhado(fim), estado.meta)
        } else {
            VariosDias(m, estado.dias, fim, periodo, estado.meta)
        }
        Apoio(EXPLICACAO.getValue(m), Modifier.padding(horizontal = 4.dp))
    }
}

private fun nomeDoPeriodo(fim: LocalDate, dias: Int, hoje: LocalDate): String {
    val f = DateTimeFormatter.ofPattern("d 'de' MMM", PtBr)
    return when {
        dias > 1 -> "${fim.minusDays(dias - 1L).format(f)} a ${fim.format(f)}"
        fim == hoje -> "Hoje"
        fim == hoje.minusDays(1) -> "Ontem"
        else -> fim.format(f)
    }
}

@Composable
private fun Destaque(valor: String, apoio: String) {
    Text(valor, style = MaterialTheme.typography.displayMedium)
    Apoio(apoio, Modifier.padding(bottom = 16.dp))
}

@Composable
private fun SemDados() = Cartao {
    Text("Sem dados", style = MaterialTheme.typography.titleMedium)
    Apoio("A pulseira não registrou esta medida neste período.")
}

@Composable
private fun UmDia(m: Metrica, dia: Dia, d: DiaDetalhado, meta: Int) {
    val inicio = d.data.atStartOfDay(ZoneId.systemDefault()).toInstant()
    when (m) {
        Metrica.PASSOS -> {
            val passos = dia.passos ?: return SemDados()
            Cartao {
                Destaque(Resumo.numero(passos.toDouble()), "${Math.round(passos * 100.0 / meta)}% da meta de ${Resumo.numero(meta.toDouble())}")
                GraficoBarras(
                    d.passosPorHora.map { p -> p?.let { Barra(0.0, it.toDouble()) } }, Escala(0.0, redondo(d.passosPorHora.maxOf { it ?: 0 }.toDouble(), 100.0)), m.cor,
                    listOf("0h", "6h", "12h", "18h", "24h"), "Passos por hora", { h -> "Das ${h}h às ${h + 1}h: ${Resumo.numero((d.passosPorHora[h] ?: 0).toDouble())} passos" }, Resumo::numero,
                )
            }
        }
        Metrica.BATIMENTOS -> {
            if (d.batimentos.isEmpty()) return SemDados()
            Cartao {
                Destaque("${dia.bpmMin ?: "–"} a ${dia.bpmMax ?: "–"} bpm", "Média de ${dia.bpmMedio ?: "–"} bpm no dia")
                val teto = redondo(maxOf(120.0, d.batimentos.maxOf { it.valor } + 5), 20.0)
                GraficoDoDia(d.batimentos, inicio, Escala(40.0, teto), m.cor, "Batimentos ao longo do dia, de ${dia.bpmMin} a ${dia.bpmMax}", Resumo::numero)
            }
        }
        Metrica.OXIGENIO -> {
            if (d.oxigenio.isEmpty()) return SemDados()
            Cartao {
                Destaque("${Resumo.decimal(d.oxigenio.map { it.valor }.average())}%", "Média de ${d.oxigenio.size} leituras, a menor de ${Resumo.numero(d.oxigenio.minOf { it.valor })}%")
                GraficoDoDia(d.oxigenio, inicio, Escala(minOf(88.0, d.oxigenio.minOf { it.valor } - 2), 100.0), m.cor, "Oxigênio ao longo do dia", { "${Resumo.numero(it)}%" }, pontos = true, referencia = Limites().oxigenio.toDouble())
            }
        }
        Metrica.SONO -> {
            val minutos = dia.sonoMinutos ?: return SemDados()
            Cartao {
                Destaque(Resumo.duracao(minutos), d.sono?.let { "das ${hora(it.inicio)} às ${hora(it.fim)}" } ?: "Total da noite")
                val sono = d.sono
                if (sono == null || sono.etapas.isEmpty()) {
                    Apoio("A pulseira não enviou as etapas desta noite.")
                } else {
                    GraficoSono(sono, "Etapas do sono", Modifier.height(160.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), Arrangement.SpaceBetween) {
                        Text(hora(sono.inicio), style = MaterialTheme.typography.labelSmall)
                        Text(hora(sono.fim), style = MaterialTheme.typography.labelSmall)
                    }
                    TipoEtapa.entries.forEach { t ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).background(t.cor, CircleShape))
                            Text(t.nome, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(Resumo.duracao(sono.etapas.filter { it.tipo == t }.sumOf { it.minutos }), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VariosDias(m: Metrica, dias: List<Dia>, fim: LocalDate, quantos: Int, meta: Int) {
    val c = Analise.comparar(dias, m, fim, quantos)
    val media = c.media ?: return SemDados()
    Cartao {
        Destaque(m.comUnidade(media), "Média de ${c.diasComDados} ${if (c.diasComDados == 1) "dia" else "dias"} com medida")
        GraficoPeriodo(m, dias, fim, quantos, meta)
    }
    Cartao {
        Text("Comparação", style = MaterialTheme.typography.titleMedium)
        Apoio(Analise.frase(m, c, quantos), Modifier.padding(top = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(32.dp)) {
            c.menor?.let { Numero("Menor", m.comUnidade(it)) }
            c.maior?.let { Numero("Maior", m.comUnidade(it)) }
        }
    }
}

@Composable
private fun Numero(nome: String, valor: String) = Column {
    Text(nome, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(valor, style = MaterialTheme.typography.titleLarge)
}

private fun redondo(v: Double, passo: Double) = maxOf(passo, ceil(v / passo) * passo)

/** Um valor por dia: barras para totais, faixas de mínimo a máximo para batimentos e oxigênio. */
@Composable
fun GraficoPeriodo(m: Metrica, dias: List<Dia>, fim: LocalDate, quantos: Int, meta: Int) {
    val porDia = dias.associateBy { it.data }
    val datas = List(quantos) { fim.minusDays(quantos - 1L - it) }
    val barras = datas.map { data ->
        val d = porDia[data] ?: return@map null
        when (m) {
            Metrica.PASSOS -> d.passos?.let { Barra(0.0, it.toDouble()) }
            Metrica.SONO -> d.sonoMinutos?.let { Barra(0.0, it.toDouble()) }
            Metrica.BATIMENTOS -> if (d.bpmMin != null && d.bpmMax != null) Barra(d.bpmMin.toDouble(), d.bpmMax.toDouble(), d.bpmMedio?.toDouble()) else null
            Metrica.OXIGENIO -> if (d.oxigenioMin != null && d.oxigenioMedio != null) Barra(d.oxigenioMin, 100.0, d.oxigenioMedio) else null
        }
    }
    val validas = barras.filterNotNull()
    val escala = when (m) {
        Metrica.PASSOS -> Escala(0.0, redondo(maxOf(meta.toDouble(), validas.maxOfOrNull { it.ate } ?: 0.0), 1000.0))
        Metrica.SONO -> Escala(0.0, redondo(validas.maxOfOrNull { it.ate } ?: 0.0, 120.0))
        Metrica.BATIMENTOS -> Escala(minOf(40.0, validas.minOfOrNull { it.de } ?: 40.0), redondo(validas.maxOfOrNull { it.ate } ?: 0.0, 20.0))
        Metrica.OXIGENIO -> Escala(minOf(88.0, (validas.minOfOrNull { it.de } ?: 90.0) - 2), 100.0)
    }
    val f = DateTimeFormatter.ofPattern(if (quantos == 7) "EEE" else "d/M", PtBr)
    val rotulos = if (quantos == 7) datas.map { it.format(f).removeSuffix(".") } else datas.filterIndexed { i, _ -> i % 7 == 0 || i == datas.lastIndex }.map { it.format(f) }
    val completo = DateTimeFormatter.ofPattern("EEE, d/M", PtBr)
    GraficoBarras(
        barras, escala, m.cor, rotulos, "${m.nome} por dia, $quantos dias",
        detalhe = { i ->
            val b = barras[i]
            datas[i].format(completo) + ": " + when {
                b == null -> "sem dados"
                m == Metrica.BATIMENTOS -> "${Resumo.numero(b.de)} a ${Resumo.numero(b.ate)} bpm"
                m == Metrica.OXIGENIO -> "média ${Resumo.decimal(b.meio ?: 0.0)}%, menor ${Resumo.numero(b.de)}%"
                else -> m.comUnidade(b.ate)
            }
        },
        eixo = { if (m == Metrica.SONO) "${Math.round(it / 60)}h" else if (m == Metrica.OXIGENIO) "${Resumo.numero(it)}%" else Resumo.numero(it) },
        referencia = when (m) {
            Metrica.PASSOS -> meta.toDouble()
            Metrica.OXIGENIO -> Limites().oxigenio.toDouble()
            else -> null
        },
    )
}
