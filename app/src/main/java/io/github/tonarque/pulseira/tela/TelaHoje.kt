package io.github.tonarque.pulseira.tela

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.Dia
import io.github.tonarque.pulseira.Estado
import io.github.tonarque.pulseira.Metrica
import io.github.tonarque.pulseira.Nivel
import io.github.tonarque.pulseira.R
import io.github.tonarque.pulseira.Resumo
import io.github.tonarque.pulseira.Sono
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter

private val RECENTE = Duration.ofHours(24)
private val PULSEIRA_PARADA = Duration.ofHours(3)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaHoje(estado: Estado, acoes: Acoes, abrir: (Metrica) -> Unit, verAvisos: () -> Unit, verAjustes: () -> Unit, verPerfil: () -> Unit, agora: Instant = Instant.now()) {
    PullToRefreshBox(isRefreshing = estado.carregando, onRefresh = acoes.atualizar, modifier = Modifier.fillMaxSize()) {
        Tela(Modifier.fillMaxSize()) {
            val data = estado.hoje.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", PtBr)).replaceFirstChar { it.titlecase(PtBr) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Titulo("Hoje", data) }
                IconButton(verAjustes) { Icon(painterResource(R.drawable.ic_ajustes), "Ajustes") }
            }
            when {
                !estado.disponivel -> Cartao { Text("O Conexão Saúde não está disponível ou precisa ser atualizado neste celular.") }
                !estado.autorizado -> Boas(acoes.autorizar)
                else -> {
                    if (!estado.perfil.completo && !estado.carregando) ConvitePerfil(verPerfil)
                    Conteudo(estado, abrir, verAvisos, agora)
                }
            }
            estado.erro?.let { Cartao(cor = MaterialTheme.colorScheme.errorContainer) { Text("Não deu certo: $it", color = MaterialTheme.colorScheme.onErrorContainer) } }
        }
    }
}

@Composable
private fun Boas(autorizar: () -> Unit) = Cartao {
    Text("Vamos ligar sua pulseira", style = MaterialTheme.typography.titleLarge)
    Apoio("O app lê passos, batimentos, oxigênio e sono no Conexão Saúde. Libere também os dados anteriores e o acesso em segundo plano, para os avisos funcionarem com o app fechado.", Modifier.padding(vertical = 12.dp))
    Button(autorizar, Modifier.fillMaxWidth()) { Text("Autorizar leitura") }
}

@Composable
private fun Conteudo(estado: Estado, abrir: (Metrica) -> Unit, verAvisos: () -> Unit, agora: Instant) {
    val dia = estado.dias.lastOrNull() ?: Dia(estado.hoje)
    val detalhe = estado.diaDeHoje
    estado.avisos.lista.firstOrNull { it.quando > agora - RECENTE && (it.nivel.medico || it.nivel == Nivel.PULSEIRA && (detalhe?.ultimaMedida ?: it.quando) <= it.quando) }?.let { CartaoAviso(it) }

    Cartao(aoTocar = { abrir(Metrica.PASSOS) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            val passos = dia.passos ?: 0
            Anel(
                passos.toFloat() / estado.meta, Metrica.PASSOS.cor, 14.dp,
                Modifier.size(148.dp).semantics { contentDescription = "$passos passos de uma meta de ${estado.meta}" },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(dia.passos?.let { Resumo.numero(it.toDouble()) } ?: "–", style = MaterialTheme.typography.headlineMedium)
                    Apoio("passos")
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Dado("Meta", Resumo.numero(estado.meta.toDouble()))
                Dado("Distância", dia.distanciaMetros?.let { "${Resumo.decimal(it / 1000)} km" } ?: "–")
                Dado("Gasto ativo", dia.caloriasAtivas?.let { "${Resumo.numero(it)} kcal" } ?: "–")
            }
        }
    }

    Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
        val bpm = detalhe?.batimentos.orEmpty()
        val o2 = detalhe?.oxigenio.orEmpty()
        CartaoMetrica(Metrica.BATIMENTOS, bpm.lastOrNull()?.valor, bpm.lastOrNull()?.quando, Modifier.weight(1f), { abrir(Metrica.BATIMENTOS) }) { Miniatura(bpm, Metrica.BATIMENTOS.cor, it) }
        CartaoMetrica(Metrica.OXIGENIO, o2.lastOrNull()?.valor, o2.lastOrNull()?.quando, Modifier.weight(1f), { abrir(Metrica.OXIGENIO) }) { Miniatura(o2, Metrica.OXIGENIO.cor, it) }
    }

    CartaoSono(dia, detalhe?.sono) { abrir(Metrica.SONO) }

    Cartao(aoTocar = verAvisos) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Selo(R.drawable.ic_sino, MaterialTheme.colorScheme.primary)
            Column {
                Text(if (estado.avisos.ligado) "Avisos ligados" else "Avisos desligados", style = MaterialTheme.typography.titleMedium)
                Apoio(if (estado.avisos.ligado) "Você será avisado quando algo pedir um médico" else "Toque para ser avisado quando algo pedir um médico")
            }
        }
    }

    val ultima = detalhe?.ultimaMedida
    if (!estado.carregando) Apoio(
        when {
            ultima == null -> "A pulseira ainda não enviou medidas hoje. Abra o Mi Fitness para sincronizar."
            ultima < agora - PULSEIRA_PARADA -> "Última medida da pulseira às ${hora(ultima)}. Abra o Mi Fitness para sincronizar."
            else -> "Última medida da pulseira às ${hora(ultima)}"
        },
        Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun Dado(nome: String, valor: String) = Column {
    Text(nome, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(valor, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun CartaoMetrica(m: Metrica, valor: Double?, quando: Instant?, modifier: Modifier, abrir: () -> Unit, grafico: @Composable (Modifier) -> Unit) = Cartao(modifier.fillMaxHeight(), abrir) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Selo(m.icone, m.cor)
        Text(m.nome, style = MaterialTheme.typography.titleSmall)
    }
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
        Text(valor?.let(Resumo::numero) ?: "–", style = MaterialTheme.typography.headlineMedium)
        Text(" ${m.unidade}", Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Apoio(quando?.let { "às ${hora(it)}" } ?: "sem dados")
    Spacer(Modifier.height(12.dp))
    grafico(Modifier.fillMaxWidth().height(40.dp))
}

@Composable
private fun CartaoSono(dia: Dia, sono: Sono?, abrir: () -> Unit) = Cartao(aoTocar = abrir) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Selo(Metrica.SONO.icone, Metrica.SONO.cor)
        Text(Metrica.SONO.nome, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Icon(painterResource(R.drawable.ic_avancar), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(dia.sonoMinutos?.let(Resumo::duracao) ?: "–", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineMedium)
    Apoio(sono?.let { "das ${hora(it.inicio)} às ${hora(it.fim)}" } ?: "sem dados desta noite")
    if (sono != null && sono.etapas.isNotEmpty()) Box(Modifier.padding(top = 14.dp)) { GraficoSono(sono, "Etapas do sono desta noite", Modifier.height(64.dp)) }
}
