package io.github.tonarque.pulseira.tela

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.Estado
import io.github.tonarque.pulseira.Limites
import io.github.tonarque.pulseira.Regras
import java.time.Instant

private fun regras(l: Limites) = listOf(
    "Procure atendimento hoje" to listOf(
        "Oxigênio em ${l.oxigenio}% ou menos em 3 leituras seguidas",
        "Coração acima de ${l.bpmAlto} bpm por 10 minutos ou mais, quase sem passos",
        "Coração abaixo de ${l.bpmBaixo} bpm por 10 minutos ou mais",
    ),
    "Marque uma consulta" to listOf(
        "Coração acima de 100 bpm quase sem passos em 3 dos últimos 7 dias",
        "Oxigênio em ${l.oxigenio}% ou menos várias vezes em 3 dos últimos 7 dias",
    ),
    "Pulseira" to listOf("6 horas sem dados novos, entre 8h e 22h. Sem dados, os outros avisos não funcionam"),
)

@Composable
fun TelaAvisos(estado: Estado, acoes: Acoes, semNotificacao: Boolean) {
    val avisos = estado.avisos
    var confirmar by remember { mutableStateOf(false) }
    Tela(Modifier.fillMaxSize()) {
        Titulo("Avisos", "Quando algo pede um médico ou a pulseira para")
        Cartao {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (avisos.ligado) "Ligados" else "Desligados", style = MaterialTheme.typography.titleLarge)
                    Apoio(
                        when {
                            !avisos.ligado -> "O celular e a pulseira avisam você"
                            avisos.verificado == 0L -> "Primeira verificação em andamento…"
                            else -> "Verificado em ${diaHora(Instant.ofEpochMilli(avisos.verificado))}"
                        }
                    )
                }
                Switch(avisos.ligado, { if (it) acoes.ligarAvisos() else confirmar = true }, Modifier.semantics { contentDescription = "Avisos" })
            }
            if (semNotificacao) Apoio("Falta liberar as notificações em Configurações, Aplicativos, Pulseira Claude, Notificações.", Modifier.padding(top = 12.dp))
            if (avisos.ligado && !estado.segundoPlano) {
                Apoio("Por enquanto só verifica com o app aberto. Permita o acesso em segundo plano.", Modifier.padding(top = 12.dp))
                TextButton(acoes.autorizar) { Text("Permitir") }
            }
        }

        if (avisos.ligado) {
            avisos.lista.forEach { CartaoAviso(it) }
            if (avisos.lista.isEmpty()) Cartao {
                Text("Nenhum aviso", style = MaterialTheme.typography.titleMedium)
                Apoio("As regras não encontraram nada até agora. Isso não quer dizer que está tudo bem com a saúde.")
            }
        }

        Cartao {
            Text("Receber na pulseira", style = MaterialTheme.typography.titleMedium)
            Apoio("1. Toque em Enviar teste, com os avisos ligados.\n2. No Mi Fitness, abra Dispositivo, Notificações e chamadas, Notificações de aplicativos.\n3. Ligue e escolha Pulseira Claude na lista.\n4. Envie outro teste. A pulseira deve vibrar.", Modifier.padding(top = 6.dp, bottom = 12.dp))
            OutlinedButton(acoes.testarAviso, Modifier.fillMaxWidth(), enabled = avisos.ligado) { Text("Enviar teste") }
        }

        Cartao {
            Text("Quando o app avisa", style = MaterialTheme.typography.titleMedium)
            regras(estado.perfil.limites).forEach { (nivel, casos) ->
                Text(nivel, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                casos.forEach { Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium) }
            }
            val faltam = Regras.NOITES_PARA_COMPARAR + Regras.NOITES_SEGUIDAS - avisos.noites
            Apoio(
                "Treinos anotados no Diário não contam como batimento alto. O app também anota, sem notificar, batimentos do sono acima do seu normal." +
                    if (avisos.ligado && faltam > 0) " Para conhecer seu normal, faltam $faltam ${if (faltam == 1) "noite" else "noites"}." else "",
                Modifier.padding(top = 14.dp),
            )
        }

        Apoio("Os avisos podem atrasar horas, porque dependem da sincronização da pulseira. Não servem para emergências: com dor no peito, falta de ar, confusão ou desmaio, ligue 192.", Modifier.padding(horizontal = 4.dp))
    }
    if (confirmar) AlertDialog(
        onDismissRequest = { confirmar = false },
        title = { Text("Desligar os avisos?") },
        text = { Text("O app para de verificar e apaga a lista de avisos guardada neste celular.") },
        confirmButton = {
            TextButton({
                confirmar = false
                acoes.desligarAvisos()
            }) { Text("Desligar") }
        },
        dismissButton = { TextButton({ confirmar = false }) { Text("Cancelar") } },
    )
}
