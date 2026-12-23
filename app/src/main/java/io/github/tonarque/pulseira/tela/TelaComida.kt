package io.github.tonarque.pulseira.tela

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tonarque.pulseira.Agua
import io.github.tonarque.pulseira.Alimento
import io.github.tonarque.pulseira.Andamento
import io.github.tonarque.pulseira.Comida
import io.github.tonarque.pulseira.Estado
import io.github.tonarque.pulseira.Metrica
import io.github.tonarque.pulseira.Nutricao
import io.github.tonarque.pulseira.R
import io.github.tonarque.pulseira.Refeicao
import io.github.tonarque.pulseira.Resumo
import io.github.tonarque.pulseira.dia
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt

private const val COPO = 200

@Composable
fun TelaComida(estado: Estado, acoes: Acoes, abrirPerfil: () -> Unit, buscaInicial: String? = null) {
    var diasAtras by rememberSaveable { mutableIntStateOf(0) }
    var adicionar by rememberSaveable { mutableStateOf(if (buscaInicial != null) Refeicao.ALMOCO else null) }
    val data = estado.hoje.minusDays(diasAtras.toLong())
    BackHandler(adicionar != null) { adicionar = null }
    AnimatedContent(adicionar, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "comida") { r ->
        if (r != null) Buscar(r, data, estado, acoes, buscaInicial.orEmpty()) { adicionar = null }
        else Prato(estado, acoes, data, diasAtras, { diasAtras = it }, abrirPerfil) { adicionar = it }
    }
}

@Composable
private fun Prato(estado: Estado, acoes: Acoes, data: LocalDate, atras: Int, mudarDia: (Int) -> Unit, abrirPerfil: () -> Unit, adicionar: (Refeicao) -> Unit) {
    val meta = remember(estado.perfil, estado.hoje) { Nutricao.meta(estado.perfil, estado.hoje.year) }
    val hoje = remember(data, estado.comidas, estado.aguas) { Nutricao.dia(data, estado.comidas, estado.aguas) }
    val doDia = estado.comidas.filter { it.quando.dia() == data }
    Tela(Modifier.fillMaxSize()) {
        Titulo("Comida", "Anote o que comeu, sem precisar ser exato")
        Semana(estado.hoje, atras, estado.comidas.map { it.quando.dia() }.toSet(), mudarDia)
        if (!meta.esconderCalorias) Cartao {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                val kcal = hoje.total.kcal
                Anel(if (meta.kcal != null) (kcal / meta.kcal).toFloat() else 0f, MaterialTheme.colorScheme.primary, 13.dp, Modifier.size(136.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Resumo.numero(kcal), style = MaterialTheme.typography.headlineMedium)
                        Apoio(meta.kcal?.let { "de ${Resumo.numero(it.toDouble())} kcal" } ?: "kcal")
                    }
                }
                Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                    Barrinha("Proteína", hoje.total.proteina, meta.proteina?.toDouble(), "g", Metrica.BATIMENTOS.cor)
                    Barrinha("Fibras", hoje.total.fibra, 25.0.takeIf { meta.kcal != null }, "g", Metrica.PASSOS.cor)
                    Barrinha("Frutas e verduras", hoje.frutasVerduras.toDouble(), 400.0, "g", Metrica.OXIGENIO.cor)
                }
            }
        }
        meta.aviso?.let { Cartao(cor = MaterialTheme.colorScheme.secondaryContainer) {
            Text(it, style = MaterialTheme.typography.bodyMedium)
            if (!estado.perfil.completo) TextButton(abrirPerfil) { Text("Completar perfil") }
        } }
        CartaoAgua(hoje.aguaMl, { acoes.beber(Agua(UUID.randomUUID().toString(), quandoFoi(data, estado.hoje, null), COPO)) }) {
            estado.aguas.firstOrNull { it.quando.dia() == data }?.let { acoes.apagarAgua(it.id) }
        }
        Refeicao.entries.forEach { r ->
            val itens = doDia.filter { it.refeicao == r }
            Cartao(Modifier.animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(r.emoji, fontSize = 24.sp)
                    Column(Modifier.weight(1f)) {
                        Text(r.nome, style = MaterialTheme.typography.titleMedium)
                        if (itens.isNotEmpty() && !meta.esconderCalorias) Apoio("${Resumo.numero(itens.sumOf { it.nutrientes.kcal })} kcal")
                    }
                    FilledTonalButton({ adicionar(r) }) { Text("Adicionar") }
                }
                itens.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c.nome, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Apoio(if (c.gramas > 0) "${c.gramas} g" else "")
                        IconButton({ acoes.apagarComida(c.id) }, Modifier.size(40.dp)) { Icon(painterResource(R.drawable.ic_fechar), "Apagar ${c.nome}", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        val plano = remember(meta, estado.comidas, estado.aguas, estado.hoje) {
            Nutricao.plano(meta, (59 downTo 0).map { Nutricao.dia(estado.hoje.minusDays(it.toLong()), estado.comidas, estado.aguas) })
        }
        if (plano.isNotEmpty()) Plano(plano)
        if (!meta.esconderCalorias) Apoio("Estimativas para adultos saudáveis. Alimentos da tabela TACO (NEPA/Unicamp). Não substitui um nutricionista.", Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun Barrinha(nome: String, valor: Double, alvo: Double?, unidade: String, cor: Color) = Column {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(nome, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(Resumo.numero(valor) + (alvo?.let { "/${Resumo.numero(it)}" } ?: "") + " $unidade", style = MaterialTheme.typography.labelMedium)
    }
    if (alvo != null) {
        val f by animateFloatAsState((valor / alvo).toFloat().coerceIn(0f, 1f), spring(stiffness = 90f), label = nome)
        val trilho = MaterialTheme.colorScheme.surfaceContainerHighest
        Canvas(Modifier.fillMaxWidth().padding(top = 4.dp).height(7.dp)) {
            val raio = CornerRadius(size.height / 2)
            drawRoundRect(trilho, cornerRadius = raio)
            if (f > 0f) drawRoundRect(cor, size = Size((size.width * f).coerceAtLeast(size.height), size.height), cornerRadius = raio)
        }
    }
}

@Composable
private fun CartaoAgua(ml: Int, beber: () -> Unit, desfazer: () -> Unit) = Cartao {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        val cheio by animateFloatAsState((ml % 2000 / 2000f).let { if (ml > 0 && it == 0f) 1f else it }, spring(dampingRatio = 0.5f, stiffness = 120f), label = "agua")
        val cor = Metrica.OXIGENIO.cor
        val vidro = MaterialTheme.colorScheme.surfaceContainerHighest
        Canvas(Modifier.size(34.dp, 46.dp)) {
            val r = CornerRadius(8.dp.toPx())
            drawRoundRect(vidro, cornerRadius = r)
            val h = size.height * cheio.coerceIn(0f, 1f)
            if (h > 0f) drawRoundRect(cor, androidx.compose.ui.geometry.Offset(0f, size.height - h), Size(size.width, h), r)
        }
        Column(Modifier.weight(1f)) {
            Text("Água", style = MaterialTheme.typography.titleMedium)
            Apoio("${Resumo.numero(ml.toDouble())} ml")
        }
        if (ml > 0) TextButton(desfazer) { Text("Desfazer") }
        FilledTonalButton(beber) { Text("+ copo") }
    }
}

@Composable
private fun Plano(plano: List<Andamento>) = Cartao(Modifier.animateContentSize()) {
    Text("Seu plano", style = MaterialTheme.typography.titleLarge)
    Apoio("Um passo por vez. Cumpra em ${Nutricao.DIAS_PARA_AVANCAR} de 7 dias para avançar.")
    plano.forEach { a ->
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(14.dp)) {
            val cor = if (a.concluido || a.atual) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest
            Box(Modifier.size(32.dp).background(cor, CircleShape), Alignment.Center) {
                Text(if (a.concluido) "✓" else "${a.numero}", color = if (a.concluido || a.atual) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
            }
            Column(Modifier.weight(1f)) {
                Text(a.passo.titulo, style = MaterialTheme.typography.titleMedium)
                if (a.atual) {
                    Text(a.passo.texto, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.padding(vertical = 10.dp).semantics { contentDescription = "Cumprido em ${a.feitos} dos últimos ${a.dias.size} dias" }, Arrangement.spacedBy(6.dp)) {
                        a.dias.forEach { Box(Modifier.size(18.dp).background(if (it) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)) }
                    }
                    Apoio(a.passo.dica)
                } else Apoio(if (a.concluido) "Concluído" else "Depois do passo ${a.numero - 1}")
            }
        }
    }
}

/** Hoje usa a hora atual. Em outro dia, uma hora típica da refeição. */
private fun quandoFoi(data: LocalDate, hoje: LocalDate, r: Refeicao?): Instant {
    if (data == hoje) return Instant.now()
    val h = when (r) {
        Refeicao.CAFE -> 8
        Refeicao.LANCHE -> 16
        Refeicao.JANTAR -> 20
        else -> 12
    }
    return data.atTime(h, 30).atZone(ZoneId.systemDefault()).toInstant()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Buscar(r: Refeicao, data: LocalDate, estado: Estado, acoes: Acoes, inicial: String, sair: () -> Unit) {
    var texto by rememberSaveable { mutableStateOf(inicial) }
    var escolhido by remember { mutableStateOf<Alimento?>(null) }
    var manual by rememberSaveable { mutableStateOf(false) }
    val achados by produceState(emptyList<Alimento>(), texto) { value = acoes.buscarAlimento(texto) }
    val esconder = Nutricao.meta(estado.perfil, estado.hoje.year).esconderCalorias
    val recentes by produceState(emptyList<Alimento>(), estado.comidas) { value = acoes.alimentos(estado.comidas.mapNotNull { it.alimento }.distinct().take(12)) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(sair) { Icon(painterResource(R.drawable.ic_voltar), "Voltar") }
            Text(r.nome, style = MaterialTheme.typography.headlineSmall)
        }
        OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), placeholder = { Text("Buscar: arroz, feijão, banana…") }, singleLine = true, shape = CircleShape)
        val lista = if (texto.isBlank()) recentes else achados
        LazyColumn(Modifier.weight(1f)) {
            if (texto.isBlank() && recentes.isNotEmpty()) item { Apoio("Usados há pouco", Modifier.padding(vertical = 8.dp)) }
            items(lista, key = { it.id }) { a ->
                Column(Modifier.animateItem().clickable { escolhido = a }.padding(vertical = 12.dp, horizontal = 4.dp).fillMaxWidth()) {
                    Text(a.nome, style = MaterialTheme.typography.bodyLarge)
                    Apoio(if (esconder) a.categoria else "${Resumo.numero(a.kcal)} kcal em 100 g")
                }
                HorizontalDivider()
            }
            item {
                TextButton({ manual = true }, Modifier.padding(vertical = 8.dp)) { Text(if (texto.isNotBlank() && achados.isEmpty()) "Não achei. Adicionar “$texto” à mão" else "Adicionar à mão") }
            }
        }
    }
    fun guardar(nome: String, categoria: String, gramas: Int, n: io.github.tonarque.pulseira.Nutrientes, id: Int?) {
        acoes.comer(Comida(UUID.randomUUID().toString(), nome, categoria, r, quandoFoi(data, estado.hoje, r), gramas, n, id))
        escolhido = null
        manual = false
        sair()
    }
    escolhido?.let { a ->
        ModalBottomSheet({ escolhido = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            FolhaPorcao(a, esconder) { g -> guardar(a.nome, a.categoria, g, a.porcao(g), a.id) }
        }
    }
    if (manual) ModalBottomSheet({ manual = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        var nome by rememberSaveable { mutableStateOf(texto) }
        var kcal by rememberSaveable { mutableStateOf("") }
        Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
            Text("Adicionar à mão", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(nome, { nome = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("O que comeu") }, singleLine = true)
            if (!esconder) OutlinedTextField(kcal, { v -> kcal = v.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth(), label = { Text("Calorias, se souber (veja o rótulo)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button({ guardar(nome.trim(), "Outros", 0, io.github.tonarque.pulseira.Nutrientes(kcal = kcal.toDoubleOrNull() ?: 0.0), null) }, Modifier.fillMaxWidth(), enabled = nome.isNotBlank()) { Text("Adicionar") }
        }
    }
}

@Composable
fun FolhaPorcao(a: Alimento, esconder: Boolean, adicionar: (Int) -> Unit) {
    var valor by rememberSaveable { mutableFloatStateOf(100f) }
    val gramas = (valor / 5).roundToInt() * 5
    val n = a.porcao(gramas)
    Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Text(a.nome, style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$gramas", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
            Text(" g", Modifier.weight(1f).padding(bottom = 7.dp), style = MaterialTheme.typography.titleMedium)
            if (!esconder) Text("${Resumo.numero(n.kcal)} kcal", Modifier.padding(bottom = 5.dp), style = MaterialTheme.typography.titleLarge)
        }
        Slider(valor, { valor = it }, Modifier.semantics { contentDescription = "Quantidade em gramas" }, valueRange = 5f..500f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(25, 50, 100, 150, 200).forEach { g -> FilterChip(gramas == g, { valor = g.toFloat() }, { Text("$g") }) } }
        Apoio("Referência: colher de sopa cheia, perto de 25 g. Concha de feijão, perto de 100 g. Bife médio, perto de 100 g.")
        if (!esconder) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            listOf("Proteína" to n.proteina, "Carboidrato" to n.carbo, "Gordura" to n.gordura, "Fibras" to n.fibra).forEach { (nome, v) ->
                Column {
                    Text("${Resumo.decimal(v)} g", style = MaterialTheme.typography.titleMedium)
                    Text(nome, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Button({ adicionar(gramas) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Adicionar") }
    }
}
