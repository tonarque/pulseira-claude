package io.github.tonarque.pulseira.tela

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.Condicao
import io.github.tonarque.pulseira.Limites
import io.github.tonarque.pulseira.Objetivo
import io.github.tonarque.pulseira.Perfil
import io.github.tonarque.pulseira.R
import io.github.tonarque.pulseira.Resumo
import io.github.tonarque.pulseira.Rotina
import io.github.tonarque.pulseira.Sexo
import kotlin.math.roundToInt

private val Guardar = Saver<Perfil, String>({ it.json().toString() }, { Perfil.ler(it) })
private val PAGINAS = listOf("Sobre você", "Seu corpo", "Sua rotina", "Sua saúde", "Seu objetivo")

@Composable
fun TelaPerfil(inicial: Perfil, ano: Int, sair: () -> Unit, salvar: (Perfil) -> Unit, paginaInicial: Int = 0) {
    var p by rememberSaveable(stateSaver = Guardar) {
        mutableStateOf(inicial.copy(nascimento = inicial.nascimento ?: (ano - 30), altura = inicial.altura ?: 170, peso = inicial.peso ?: 70.0))
    }
    var pagina by rememberSaveable { mutableIntStateOf(paginaInicial) }
    val avanco by animateFloatAsState((pagina + 1f) / PAGINAS.size, spring(stiffness = 120f), label = "avanco")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (pagina == 0) sair() else pagina-- }) { Icon(painterResource(R.drawable.ic_voltar), "Voltar") }
            LinearProgressIndicator({ avanco }, Modifier.weight(1f).padding(horizontal = 8.dp).height(8.dp).semantics { contentDescription = "Parte ${pagina + 1} de ${PAGINAS.size}" }, drawStopIndicator = {})
        }
        AnimatedContent(
            pagina, Modifier.weight(1f),
            transitionSpec = {
                val lado = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 3 * lado } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 * lado } + fadeOut())
            },
            label = "pagina",
        ) { n ->
            Tela(Modifier.fillMaxSize()) {
                Titulo(PAGINAS[n])
                when (n) {
                    0 -> SobreVoce(p, ano) { p = it }
                    1 -> Corpo(p) { p = it }
                    2 -> Rotina.entries.forEach { r -> Opcao(r.nome, r.exemplo, p.rotina == r) { p = p.copy(rotina = r) } }
                    3 -> Saude(p) { p = it }
                    else -> Objetivos(p) { p = it }
                }
            }
        }
        Button({ if (pagina == PAGINAS.lastIndex) salvar(p) else pagina++ }, Modifier.fillMaxWidth().padding(16.dp).height(52.dp)) {
            Text(if (pagina == PAGINAS.lastIndex) "Salvar perfil" else "Continuar")
        }
    }
}

/** Número grande com uma barra para arrastar. */
@Composable
fun Arrastar(nome: String, valor: Float, faixa: ClosedFloatingPointRange<Float>, texto: String, unidade: String, mudar: (Float) -> Unit) {
    Text(nome, style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(texto, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
        Text(" $unidade", Modifier.padding(bottom = 7.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Slider(valor.coerceIn(faixa), mudar, Modifier.semantics { contentDescription = nome }, valueRange = faixa)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SobreVoce(p: Perfil, ano: Int, mudar: (Perfil) -> Unit) {
    val idade = p.idade(ano) ?: 30
    Cartao { Arrastar("Idade", idade.toFloat(), 10f..100f, "$idade", "anos") { mudar(p.copy(nascimento = ano - it.roundToInt())) } }
    Cartao {
        Text("Sexo", style = MaterialTheme.typography.titleMedium)
        Apoio("Usado só na conta de energia, que é diferente para cada corpo.", Modifier.padding(vertical = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Sexo.entries.forEach { s -> FilterChip(p.sexo == s, { mudar(p.copy(sexo = s)) }, { Text(s.nome) }) }
        }
    }
    Apoio("Seu perfil fica neste celular. Ele só vai ao seu servidor se você ligar isso em Ajustes.", Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun Corpo(p: Perfil, mudar: (Perfil) -> Unit) {
    val altura = p.altura ?: 170
    val peso = p.peso ?: 70.0
    Cartao {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) { Arrastar("Altura", altura.toFloat(), 120f..220f, Resumo.decimalFixo(altura / 100.0, 2), "m") { mudar(p.copy(altura = it.roundToInt())) } }
            Figura(altura)
        }
    }
    Cartao { Arrastar("Peso", peso.toFloat(), 30f..200f, Resumo.decimal(peso), "kg") { mudar(p.copy(peso = (it * 2).roundToInt() / 2.0)) } }
}

/** Uma pessoa ao lado de uma régua. Só a altura muda. */
@Composable
private fun Figura(altura: Int) {
    val fracao by animateFloatAsState(0.45f + 0.55f * (altura - 120) / 100f, spring(dampingRatio = 0.55f), label = "altura")
    val cor = MaterialTheme.colorScheme.primary
    val regua = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.size(64.dp, 132.dp)) {
        for (i in 0..10) drawLine(regua, Offset(size.width * (if (i % 5 == 0) 0.78f else 0.88f), size.height * i / 10), Offset(size.width, size.height * i / 10), 1.5.dp.toPx())
        val h = size.height * fracao
        val topo = size.height - h
        val cabeca = h * 0.095f
        val x = size.width * 0.36f
        drawCircle(cor, cabeca, Offset(x, topo + cabeca))
        val largura = size.height * 0.16f
        drawRoundRect(cor, Offset(x - largura / 2, topo + cabeca * 2.35f), Size(largura, h - cabeca * 2.35f), CornerRadius(largura / 2))
    }
}

@Composable
private fun Opcao(nome: String, apoio: String, escolhida: Boolean, escolher: () -> Unit) {
    val cor by animateColorAsState(if (escolhida) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer, label = "cor")
    Cartao(aoTocar = escolher, cor = cor) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(nome, style = MaterialTheme.typography.titleMedium)
                Apoio(apoio)
            }
            RadioButton(escolhida, null)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Saude(p: Perfil, mudar: (Perfil) -> Unit) {
    Cartao {
        Text("Você tem alguma destas condições?", style = MaterialTheme.typography.titleMedium)
        Apoio("Toque nas que já foram ditas por um médico. Pode pular.", Modifier.padding(vertical = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Condicao.entries.forEach { c ->
                FilterChip(c in p.condicoes, { mudar(p.copy(condicoes = if (c in p.condicoes) p.condicoes - c else p.condicoes + c)) }, { Text(c.nome) })
            }
        }
    }
    Cartao {
        Text("Remédios de uso contínuo", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(p.remedios, { mudar(p.copy(remedios = it.take(300))) }, Modifier.fillMaxWidth().padding(top = 8.dp), placeholder = { Text("Ex.: losartana 50 mg, de manhã") })
        Apoio("Aparece no relatório para o médico. O app não verifica doses nem combinações.", Modifier.padding(top = 8.dp))
    }
    Cartao {
        val l = p.limitesDoMedico
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Meu médico definiu outros limites", style = MaterialTheme.typography.titleMedium)
                Apoio("Muda quando o app avisa. Não ligue por conta própria.")
            }
            Switch(l != null, { mudar(p.copy(limitesDoMedico = if (it) Limites() else null)) }, Modifier.semantics { contentDescription = "Limites do médico" })
        }
        AnimatedVisibility(l != null) {
            val v = l ?: Limites()
            Column(Modifier.padding(top = 12.dp)) {
                Arrastar("Batimentos altos acima de", v.bpmAlto.toFloat(), 100f..150f, "${v.bpmAlto}", "bpm") { mudar(p.copy(limitesDoMedico = v.copy(bpmAlto = it.roundToInt()))) }
                Arrastar("Batimentos baixos abaixo de", v.bpmBaixo.toFloat(), 30f..55f, "${v.bpmBaixo}", "bpm") { mudar(p.copy(limitesDoMedico = v.copy(bpmBaixo = it.roundToInt()))) }
                Arrastar("Oxigênio baixo em", v.oxigenio.toFloat(), 85f..95f, "${v.oxigenio}", "% ou menos") { mudar(p.copy(limitesDoMedico = v.copy(oxigenio = it.roundToInt()))) }
            }
        }
    }
}

@Composable
private fun Objetivos(p: Perfil, mudar: (Perfil) -> Unit) {
    // Metas de peso ficam de fora quando pedem acompanhamento.
    val semPeso = p.condicoes.any { it == Condicao.TRANSTORNO || it == Condicao.GESTANTE }
    Objetivo.entries.filter { !semPeso || it == Objetivo.COMER_MELHOR }.forEach { o ->
        Opcao(o.nome, o.apoio, p.objetivo == o || semPeso) { mudar(p.copy(objetivo = o)) }
    }
    Apoio("O app sugere passos pequenos e estimativas. Para um plano feito para você, procure um nutricionista.", Modifier.padding(horizontal = 4.dp))
}

/** Convite que aparece em Hoje até o perfil ser preenchido. */
@Composable
fun ConvitePerfil(abrir: () -> Unit) = Cartao(cor = MaterialTheme.colorScheme.secondaryContainer) {
    Text("Conte um pouco sobre você", style = MaterialTheme.typography.titleMedium)
    Text("Leva um minuto. O relatório fica mais útil e a aba Comida ganha metas.", Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(abrir) { Text("Criar meu perfil") }
}
