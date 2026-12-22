package io.github.tonarque.pulseira.tela

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.Analise
import io.github.tonarque.pulseira.Estado
import io.github.tonarque.pulseira.Metrica
import io.github.tonarque.pulseira.R

@Composable
fun TelaRelatorios(estado: Estado, acoes: Acoes) {
    var quantos by rememberSaveable { mutableStateOf(7) }
    Tela(Modifier.fillMaxSize()) {
        Titulo("Relatórios", "Sua média, comparada com o período anterior")
        Escolhas(listOf("7 dias" to 7, "30 dias" to 30), quantos) { quantos = it }
        val comDados = estado.dias.takeLast(quantos).count { it.temDados }
        if (comDados == 0) {
            Cartao { Text(if (estado.carregando) "Lendo os dados…" else "Ainda não há dados neste período.") }
        } else {
            if (comDados < quantos) Apoio("Há medidas em $comDados de $quantos dias. As médias usam só esses dias.", Modifier.padding(horizontal = 4.dp))
            Metrica.entries.forEach { m ->
                val c = Analise.comparar(estado.dias, m, estado.hoje, quantos)
                Cartao {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Selo(m.icone, m.cor)
                        Text(m.nome, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(c.media?.let(m::comUnidade) ?: "–", style = MaterialTheme.typography.titleLarge)
                    }
                    Apoio(Analise.frase(m, c, quantos), Modifier.padding(top = 8.dp, bottom = 12.dp))
                    if (c.media != null) GraficoPeriodo(m, estado.dias, estado.hoje, quantos, estado.meta)
                }
            }
            Cartao {
                Text("Levar ao médico", style = MaterialTheme.typography.titleMedium)
                Apoio("Um PDF com médias, gráficos, avisos e a tabela dia a dia. Ele contém dados de saúde: envie só a quem você confia.", Modifier.padding(top = 4.dp, bottom = 14.dp))
                Button({ acoes.relatorio(quantos) }, Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_compartilhar), null, Modifier.padding(end = 8.dp).size(20.dp))
                    Text("Criar PDF de $quantos dias")
                }
            }
        }
    }
}
