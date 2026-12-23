package io.github.tonarque.pulseira

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import io.github.tonarque.pulseira.tela.Acoes
import io.github.tonarque.pulseira.tela.App
import io.github.tonarque.pulseira.tela.Tema
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.launch

private val VELHO = Duration.ofMinutes(5)

class MainActivity : ComponentActivity() {
    private val central: Central by viewModels()
    private var semNotificacao by mutableStateOf(false)
    private var saiu: Instant? = null

    private val pedirLeitura =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { central.atualizar() }

    private val pedirNotificacao =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { pode ->
            semNotificacao = !pode
            if (pode) central.ligarAvisos()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Esconde os dados de saude na lista de apps recentes.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        val acoes = Acoes(
            atualizar = central::atualizar,
            autorizar = { pedirLeitura.launch(central.permissoes) },
            detalhes = central::detalhes,
            mudarMeta = central::mudarMeta,
            ligarAvisos = ::ligarAvisos,
            desligarAvisos = central::desligarAvisos,
            testarAviso = central::testarAviso,
            conectar = central::conectar,
            enviar = central::enviar,
            desconectar = central::desconectar,
            relatorio = { quantos -> lifecycleScope.launch { central.relatorio(quantos)?.let { startActivity(Intent.createChooser(it, "Compartilhar relatório")) } } },
            salvarPerfil = central::salvarPerfil,
            anotar = central::anotar,
            apagarNota = central::apagarNota,
            comer = central::comer,
            apagarComida = central::apagarComida,
            beber = central::beber,
            apagarAgua = central::apagarAgua,
            buscarAlimento = central::buscarAlimento,
            alimentos = central::alimentos,
            enviarCaderno = central::enviarCaderno,
            // Abre o telefone com o numero pronto. Quem liga e a pessoa.
            ligar192 = { runCatching { startActivity(Intent(Intent.ACTION_DIAL, "tel:192".toUri())) } },
            privacidade = { startActivity(Intent(this, PrivacidadeActivity::class.java)) },
        )
        setContent { Tema { App(central.estado, acoes, semNotificacao) } }
    }

    override fun onStop() {
        super.onStop()
        saiu = Instant.now()
    }

    override fun onStart() {
        super.onStart()
        if (saiu?.let { Duration.between(it, Instant.now()) > VELHO } == true) central.atualizar()
    }

    private fun ligarAvisos() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS) else central.ligarAvisos()
    }
}
