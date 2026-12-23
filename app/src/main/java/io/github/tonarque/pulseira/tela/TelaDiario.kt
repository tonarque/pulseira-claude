package io.github.tonarque.pulseira.tela

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tonarque.pulseira.Estado
import io.github.tonarque.pulseira.Grupo
import io.github.tonarque.pulseira.INTENSIDADES
import io.github.tonarque.pulseira.Medida
import io.github.tonarque.pulseira.Nota
import io.github.tonarque.pulseira.R
import io.github.tonarque.pulseira.Resumo
import io.github.tonarque.pulseira.TipoNota
import io.github.tonarque.pulseira.dia
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaDiario(estado: Estado, acoes: Acoes) {
    var diasAtras by rememberSaveable { mutableIntStateOf(0) }
    var aberto by rememberSaveable { mutableStateOf<TipoNota?>(null) }
    val data = estado.hoje.minusDays(diasAtras.toLong())
    val doDia = estado.notas.filter { it.inicio.dia() == data }
    Tela(Modifier.fillMaxSize()) {
        Titulo("Diário", "Toque no que aconteceu")
        Semana(estado.hoje, diasAtras, estado.notas.map { it.inicio.dia() }.toSet()) { diasAtras = it }
        FilledTonalButton({ aberto = TipoNota.TEXTO }, Modifier.fillMaxWidth().height(50.dp)) { Text("✏️  Escrever uma anotação") }
        Grupo.entries.forEach { g ->
            Text(g.nome, Modifier.padding(start = 4.dp, top = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                // Os mais usados pela pessoa vem primeiro.
                val usos = estado.notas.groupingBy { it.tipo }.eachCount()
                TipoNota.entries.filter { it.grupo == g && it != TipoNota.TEXTO }.sortedByDescending { usos[it] ?: 0 }.forEach { t -> Atalho(t) { aberto = t } }
            }
        }
        Cartao(Modifier.animateContentSize()) {
            Text(if (diasAtras == 0) "Hoje" else data.format(DateTimeFormatter.ofPattern("d 'de' MMMM", PtBr)), style = MaterialTheme.typography.titleMedium)
            if (doDia.isEmpty()) Apoio("Nada anotado. As anotações ajudam a entender os batimentos e vão para o relatório.", Modifier.padding(top = 6.dp))
            doDia.forEach { n -> key(n.id) { Linha(n) { acoes.apagarNota(n.id) } } }
        }
    }
    aberto?.let { t ->
        ModalBottomSheet({ aberto = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            FolhaNota(t, data, estado.hoje, acoes.ligar192) {
                acoes.anotar(it)
                aberto = null
            }
        }
    }
}

/** Os últimos 7 dias. Um ponto marca os que têm anotação. */
@Composable
fun Semana(hoje: LocalDate, escolhido: Int, comDados: Set<LocalDate>, escolher: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        for (atras in 6 downTo 0) {
            val d = hoje.minusDays(atras.toLong())
            val sim = atras == escolhido
            val fundo by animateColorAsState(if (sim) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer, label = "dia")
            val frente = if (sim) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            Column(
                Modifier.clip(RoundedCornerShape(16.dp)).background(fundo).clickable { escolher(atras) }.width(44.dp).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(d.format(DateTimeFormatter.ofPattern("EEE", PtBr)).removeSuffix("."), style = MaterialTheme.typography.labelSmall, color = frente)
                Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleMedium, color = frente)
                Box(Modifier.padding(top = 3.dp).size(5.dp).background(if (d in comDados) frente else fundo, CircleShape))
            }
        }
    }
}

@Composable
private fun Atalho(t: TipoNota, tocar: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Anotar ${t.nome}", onClick = tocar).width(82.dp).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(58.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape), Alignment.Center) { Text(t.emoji, fontSize = 26.sp) }
        Text(t.nome, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, minLines = 2)
    }
}

@Composable
private fun Linha(n: Nota, apagar: () -> Unit) {
    // Entra com um pequeno salto.
    val escala = remember { Animatable(0.85f) }
    LaunchedEffect(Unit) { escala.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).graphicsLayer { scaleX = escala.value; scaleY = escala.value }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape), Alignment.Center) { Text(n.tipo.emoji, fontSize = 19.sp) }
        Column(Modifier.weight(1f)) {
            Text(listOf(n.tipo.nome, n.resumo).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.titleSmall)
            Apoio(listOf(hora(n.inicio), n.texto).filter { it.isNotEmpty() }.joinToString("  "))
        }
        IconButton(apagar) { Icon(painterResource(R.drawable.ic_fechar), "Apagar ${n.tipo.nome}", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun FolhaNota(t: TipoNota, data: LocalDate, hoje: LocalDate, ligar192: () -> Unit, agora: Instant = Instant.now(), salvar: (Nota) -> Unit) {
    var minutos by rememberSaveable { mutableFloatStateOf(30f) }
    var forca by rememberSaveable { mutableIntStateOf(2) }
    var texto by rememberSaveable { mutableStateOf("") }
    // Em outro dia comeca ao meio-dia. Hoje, comeca em agora menos o tempo escolhido.
    var horas by rememberSaveable { mutableFloatStateOf(0f) }
    var hora by rememberSaveable { mutableFloatStateOf(12f) }
    val vibrar = LocalHapticFeedback.current
    val passo = (minutos / 5).roundToInt() * 5

    Column(Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t.emoji, fontSize = 34.sp)
            Text(t.nome, style = MaterialTheme.typography.headlineSmall)
        }
        if (t.urgente) Cartao(cor = MaterialTheme.colorScheme.errorContainer) {
            val cor = MaterialTheme.colorScheme.onErrorContainer
            Text("Está sentindo isso agora?", style = MaterialTheme.typography.titleMedium, color = cor)
            Text("Se é forte, começou de repente ou não passa, não espere: ligue 192. Anotar aqui não chama ajuda.", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = cor)
            Button(ligar192, colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError)) { Text("Ligar 192") }
        }
        when (t.medida) {
            Medida.MINUTOS -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Anel(passo / 180f, MaterialTheme.colorScheme.primary, 12.dp, Modifier.size(150.dp), animar = false) {
                    Text(Resumo.tempo(passo), style = MaterialTheme.typography.headlineMedium)
                }
                Slider(minutos, {
                    if ((it / 5).roundToInt() != (minutos / 5).roundToInt()) vibrar.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    minutos = it
                }, Modifier.padding(top = 8.dp).semantics { contentDescription = "Duração" }, valueRange = 5f..180f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(15, 30, 45, 60, 90).forEach { m -> FilterChip(passo == m, { minutos = m.toFloat() }, { Text("$m") }) } }
            }
            Medida.INTENSIDADE -> Column {
                Text(INTENSIDADES[forca], style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                Slider(forca.toFloat(), { forca = it.roundToInt() }, Modifier.semantics { contentDescription = "Intensidade" }, valueRange = 0f..4f, steps = 3)
            }
            Medida.NENHUMA -> Unit
        }
        OutlinedTextField(texto, { texto = it.take(500) }, Modifier.fillMaxWidth(), placeholder = { Text(if (t == TipoNota.TEXTO) "Escreva o que quiser" else "Detalhes, se quiser") })
        val doDia = data == hoje
        val inicio = if (doDia) agora - Duration.ofMinutes((horas * 60).toLong() + if (t.medida == Medida.MINUTOS) passo else 0)
        else data.atStartOfDay(ZoneId.systemDefault()).plusMinutes((hora * 60).toLong()).toInstant()
        if (doDia) {
            Text(if (t.medida == Medida.MINUTOS) "Terminou" else "Quando", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                listOf(0f to "Agora", 0.5f to "Há 30 min", 1f to "Há 1 h", 2f to "Há 2 h", 4f to "Há 4 h", 8f to "Há 8 h").forEach { (h, nome) -> FilterChip(horas == h, { horas = h }, { Text(nome) }) }
            }
        } else {
            Text("Começou às ${hora(inicio)}", style = MaterialTheme.typography.titleSmall)
            Slider(hora, { hora = (it * 4).roundToInt() / 4f }, Modifier.semantics { contentDescription = "Horário" }, valueRange = 0f..23.75f)
        }
        AnimatedVisibility(t.medida == Medida.MINUTOS && doDia) { Apoio("Das ${hora(inicio)} às ${hora(inicio + Duration.ofMinutes(passo.toLong()))}") }
        Button(
            {
                val valor = when (t.medida) {
                    Medida.MINUTOS -> passo
                    Medida.INTENSIDADE -> forca + 1
                    Medida.NENHUMA -> null
                }
                salvar(Nota(UUID.randomUUID().toString(), t, inicio, valor, texto.trim()))
            },
            Modifier.fillMaxWidth().height(52.dp), enabled = t != TipoNota.TEXTO || texto.isNotBlank(),
        ) { Text("Anotar") }
    }
}
