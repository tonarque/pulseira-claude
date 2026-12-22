package io.github.tonarque.pulseira

import android.content.Intent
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
import kotlinx.coroutines.launch

private const val DIAS = 14L

class MainActivity : ComponentActivity() {
    private lateinit var tela: TextView
    private lateinit var compartilhar: Button
    private var leitor: Leitor? = null
    private var leitura: Job? = null

    private val pedirPermissao =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { atualizar() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                val dias = (0 until DIAS).map { leitor.dia(hoje.minusDays(it), autorizadas) }
                val tipos = TIPOS.map { leitor.descrever(it, autorizadas) }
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
