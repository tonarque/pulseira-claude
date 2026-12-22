package io.github.tonarque.pulseira

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val DIAS = 14L
private const val LEITURAS_SIMULTANEAS = 4

/** Lê vários itens ao mesmo tempo, mantendo a ordem e sem sobrecarregar o Conexão Saúde. */
private suspend fun <A, B> Iterable<A>.emParalelo(ler: suspend (A) -> B): List<B> = coroutineScope {
    val vagas = Semaphore(LEITURAS_SIMULTANEAS)
    map { async { vagas.withPermit { ler(it) } } }.awaitAll()
}

class MainActivity : ComponentActivity() {
    private lateinit var tela: TextView
    private lateinit var compartilhar: Button
    private var leitor: Leitor? = null
    private var leitura: Job? = null

    private val pedirPermissao =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { atualizar() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Esconde os dados de saude na lista de apps recentes.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        montarTela()
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) {
            tela.text = "O Conexão Saúde não está disponível ou precisa ser atualizado neste celular."
            return
        }
        leitor = Leitor(HealthConnectClient.getOrCreate(this))
        atualizar()
    }

    private fun montarTela() {
        val margem = (16 * resources.displayMetrics.density).toInt()
        val coluna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(margem, margem, margem, margem)
        }
        fun botao(texto: String, acao: () -> Unit) = Button(this).apply {
            text = texto
            setOnClickListener { acao() }
            coluna.addView(this)
        }
        coluna.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
        })
        botao("Autorizar leitura") { leitor?.let { pedirPermissao.launch(it.permissoes()) } }
        botao("Atualizar") { atualizar() }
        compartilhar = botao("Compartilhar resumo") { enviarResumo() }
        compartilhar.isEnabled = false
        tela = TextView(this).apply {
            textSize = 16f
            setTextIsSelectable(true)
        }
        coluna.addView(tela)
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(coluna)
        })
    }

    private fun atualizar() {
        val leitor = leitor ?: return
        leitura?.cancel()
        compartilhar.isEnabled = false
        leitura = lifecycleScope.launch {
            try {
                val autorizadas = leitor.autorizadas()
                if (autorizadas.isEmpty()) {
                    tela.text = "Toque em \"Autorizar leitura\" e escolha os dados que o app pode ver."
                    return@launch
                }
                tela.text = "Lendo os dados..."
                val hoje = LocalDate.now()
                val dias = (0 until DIAS).emParalelo { leitor.dia(hoje.minusDays(it), autorizadas) }
                val tipos = TIPOS.emParalelo { leitor.descrever(it, autorizadas) }
                tela.text = Resumo.texto(dias, tipos)
                compartilhar.isEnabled = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                tela.text = "Não foi possível ler os dados: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    private fun enviarResumo() {
        val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tela.text.toString())
        startActivity(Intent.createChooser(envio, "Compartilhar resumo"))
    }
}
