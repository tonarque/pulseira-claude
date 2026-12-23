package io.github.tonarque.pulseira

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.tonarque.pulseira.tela.Tema

private val PRIVACIDADE = listOf(
    "O que o app lê" to "Os dados de saúde que você autorizar no Conexão Saúde. Ele não altera nada lá.",
    "Avisos e relatórios" to "São feitos no próprio celular. O app guarda os últimos 20 avisos. Desligar os avisos apaga essa lista. O PDF só sai do celular se você compartilhar.",
    "Perfil, diário e comida" to "Ficam só neste celular. Se você ligar o envio em Ajustes, vão também para o seu servidor, com suas condições, remédios e sintomas. Desligar apaga do servidor.",
    "Widgets" to "Mostram seus dados na tela inicial. Quem vê o celular desbloqueado vê os números.",
    "Seu servidor" to "Se você conectar um servidor, o app envia os dados para o endereço que você digitou, com criptografia, mais ou menos de hora em hora. O servidor é seu: ninguém ligado a este projeto recebe os dados.",
    "Claude" to "Quando você conecta esse servidor ao Claude, o que ele consultar também passa pela Anthropic.",
    "Pulseira" to "Se você liberar as notificações deste app no Mi Fitness, o texto dos avisos também aparece na pulseira.",
    "Como parar" to "Em Ajustes, toque em Desconectar e escolha apagar. Isso apaga as medidas guardadas no servidor.",
    "Limites" to "Este app não é um dispositivo médico e não faz diagnóstico.",
)

class PrivacidadeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Tema {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(8.dp)) {
                        Text("Privacidade", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 8.dp))
                        PRIVACIDADE.forEach { (titulo, texto) ->
                            Text(titulo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                            Text(texto, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
