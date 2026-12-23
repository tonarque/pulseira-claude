package io.github.tonarque.pulseira.tela

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.Aviso
import io.github.tonarque.pulseira.Nivel
import io.github.tonarque.pulseira.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val PtBr: Locale = Locale.forLanguageTag("pt-BR")
fun hora(i: Instant): String = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(i)
fun diaHora(i: Instant): String = DateTimeFormatter.ofPattern("d 'de' MMM, HH:mm", PtBr).withZone(ZoneId.systemDefault()).format(i)

/** Coluna rolável com as margens padrão das telas. */
@Composable
fun Tela(modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) =
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), content = conteudo)

@Composable
fun Titulo(texto: String, apoio: String? = null) = Column(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp)) {
    Text(texto, style = MaterialTheme.typography.headlineMedium)
    if (apoio != null) Apoio(apoio)
}

@Composable
fun Apoio(texto: String, modifier: Modifier = Modifier) =
    Text(texto, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Cartao(modifier: Modifier = Modifier, aoTocar: (() -> Unit)? = null, cor: Color = MaterialTheme.colorScheme.surfaceContainer, conteudo: @Composable ColumnScope.() -> Unit) {
    val cores = CardDefaults.cardColors(containerColor = cor)
    val forma = MaterialTheme.shapes.large
    val dentro: @Composable ColumnScope.() -> Unit = { Column(Modifier.padding(18.dp), content = conteudo) }
    if (aoTocar == null) Card(modifier.fillMaxWidth(), forma, cores, content = dentro) else Card(aoTocar, modifier.fillMaxWidth(), shape = forma, colors = cores, content = dentro)
}

@Composable
fun Selo(icone: Int, cor: Color) = Box(Modifier.size(36.dp).background(cor.copy(alpha = 0.16f), CircleShape), Alignment.Center) {
    Icon(painterResource(icone), null, Modifier.size(20.dp), tint = cor)
}

@Composable
fun Escolhas(opcoes: List<Pair<String, Int>>, atual: Int, mudar: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    opcoes.forEach { (nome, valor) -> FilterChip(selected = atual == valor, onClick = { mudar(valor) }, label = { Text(nome) }) }
}

@Composable
fun CartaoAviso(a: Aviso) {
    val esquema = MaterialTheme.colorScheme
    val (fundo, frente) = when (a.nivel) {
        Nivel.HOJE -> esquema.errorContainer to esquema.onErrorContainer
        Nivel.CONSULTA -> esquema.secondaryContainer to esquema.onSecondaryContainer
        Nivel.ACOMPANHAR, Nivel.PULSEIRA -> esquema.surfaceContainer to esquema.onSurface
    }
    Cartao(cor = fundo) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_sino), null, tint = frente)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${a.nivel.nome} · ${diaHora(a.quando)}", style = MaterialTheme.typography.labelMedium, color = frente)
                Text(a.titulo, style = MaterialTheme.typography.titleMedium, color = frente)
                Text(a.texto, style = MaterialTheme.typography.bodyMedium, color = frente)
            }
        }
    }
}
