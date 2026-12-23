package io.github.tonarque.pulseira.tela

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.Estado
import io.github.tonarque.pulseira.EstadoServidor
import io.github.tonarque.pulseira.R
import io.github.tonarque.pulseira.Resumo
import java.time.Instant
import kotlin.math.roundToInt

@Composable
fun TelaAjustes(estado: Estado, acoes: Acoes, voltar: () -> Unit, verPerfil: () -> Unit) = Tela(Modifier.fillMaxSize()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(voltar) { Icon(painterResource(R.drawable.ic_voltar), "Voltar") }
        Text("Ajustes", style = MaterialTheme.typography.headlineSmall)
    }
    Cartao(aoTocar = verPerfil) {
        Text("Seu perfil", style = MaterialTheme.typography.titleMedium)
        val p = estado.perfil
        Apoio(if (p.completo) "${p.idade(estado.hoje.year)} anos, ${p.altura} cm, ${Resumo.decimal(p.peso ?: 0.0)} kg. ${p.objetivo.nome}." else "Toque para preencher")
    }
    Cartao {
        // Guarda enquanto a pessoa arrasta e grava quando solta.
        var meta by remember(estado.meta) { mutableFloatStateOf(estado.meta.toFloat()) }
        val passos = (meta / 500).roundToInt() * 500
        Text("Meta de passos", style = MaterialTheme.typography.titleMedium)
        Text(Resumo.numero(passos.toDouble()), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineMedium)
        Slider(meta, { meta = it }, Modifier.semantics { contentDescription = "Meta de passos" }, valueRange = 2000f..20000f, onValueChangeFinished = { acoes.mudarMeta(passos) })
    }
    Servidor(estado.servidor, acoes)
    if (estado.servidor.conectado) Cartao {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Enviar perfil, diário e comida", style = MaterialTheme.typography.titleMedium)
                Apoio("O Claude poderá ler também suas condições, remédios, sintomas e refeições. Desligar apaga isso do servidor.")
            }
            Switch(estado.enviarCaderno, acoes.enviarCaderno, Modifier.semantics { contentDescription = "Enviar perfil, diário e comida" })
        }
    }
    Cartao {
        Text("Dados do Conexão Saúde", style = MaterialTheme.typography.titleMedium)
        Apoio("Escolha o que o app pode ler, incluindo dados anteriores e acesso em segundo plano.", Modifier.padding(top = 4.dp, bottom = 12.dp))
        OutlinedButton(acoes.autorizar, Modifier.fillMaxWidth(), enabled = estado.disponivel) { Text("Autorizar leitura") }
    }
    OutlinedButton(acoes.privacidade, Modifier.fillMaxWidth()) { Text("Privacidade") }
    Apoio("Este app não é um dispositivo médico e não faz diagnóstico.", Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun Servidor(s: EstadoServidor, acoes: Acoes) {
    var perguntar by remember { mutableStateOf(false) }
    val ocupado = s.andamento != null
    Cartao {
        Text("Seu servidor", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.padding(top = 4.dp, bottom = 12.dp), Arrangement.spacedBy(4.dp)) {
            when {
                s.andamento != null -> Apoio(s.andamento)
                s.conectado -> {
                    Apoio("Conectado a ${s.endereco.orEmpty().removePrefix("https://")}")
                    Apoio(if (s.ultimoEnvio == 0L) "Nenhum envio concluído ainda" else "Último envio em ${diaHora(Instant.ofEpochMilli(s.ultimoEnvio))}")
                }
                else -> Apoio("Conecte para o Claude poder ler estes dados.")
            }
            s.erro?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        }
        if (s.conectado) {
            Button(acoes.enviar, Modifier.fillMaxWidth(), enabled = !ocupado) { Text("Enviar agora") }
            TextButton({ perguntar = true }, Modifier.fillMaxWidth(), enabled = !ocupado) { Text("Desconectar") }
        } else {
            var endereco by rememberSaveable { mutableStateOf("") }
            // A senha nao vai para o estado salvo do Android.
            var senha by remember { mutableStateOf("") }
            OutlinedTextField(endereco, { endereco = it }, Modifier.fillMaxWidth(), label = { Text("Endereço") }, placeholder = { Text("https://…workers.dev") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            OutlinedTextField(senha, { senha = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), label = { Text("Senha do servidor") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            Button({ acoes.conectar(endereco, senha) }, Modifier.fillMaxWidth(), enabled = !ocupado) { Text("Conectar e enviar") }
        }
    }
    if (perguntar) AlertDialog(
        onDismissRequest = { perguntar = false },
        title = { Text("Desconectar o servidor") },
        text = { Text("Apagar remove todas as medidas guardadas no servidor e não dá para desfazer. Os dados do Conexão Saúde continuam no celular.") },
        confirmButton = {
            TextButton({
                perguntar = false
                acoes.desconectar(true)
            }) { Text("Apagar e desconectar") }
        },
        dismissButton = {
            Row {
                TextButton({ perguntar = false }) { Text("Cancelar") }
                TextButton({
                    perguntar = false
                    acoes.desconectar(false)
                }) { Text("Só desconectar") }
            }
        },
    )
}
