package io.github.tonarque.pulseira

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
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
    private lateinit var ajustes: Ajustes
    private lateinit var vigia: Vigia
    private lateinit var avisos: TextView
    private lateinit var chaveAvisos: Button
    private lateinit var tela: TextView
    private lateinit var situacao: TextView
    private lateinit var compartilhar: Button
    private lateinit var formulario: LinearLayout
    private lateinit var conexao: LinearLayout
    private lateinit var endereco: EditText
    private lateinit var senha: EditText
    private var leitor: Leitor? = null
    private var leitura: Job? = null
    private var servico: Job? = null
    private var autorizadas: Set<String> = emptySet()

    private val pedirPermissao =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { atualizar() }

    private val pedirNotificacao =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { pode ->
            if (pode) ligarAvisos() else avisos.setText(R.string.avisos_sem_permissao)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ajustes = Ajustes(this)
        vigia = Vigia(this)
        // Esconde os dados de saude na lista de apps recentes.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        montarTela()
        if (HealthConnectClient.getSdkStatus(this) != HealthConnectClient.SDK_AVAILABLE) {
            tela.setText(R.string.indisponivel)
            formulario.isVisible = false
            conexao.isVisible = false
            chaveAvisos.isVisible = false
            return
        }
        leitor = Leitor(HealthConnectClient.getOrCreate(this))
        EnvioPeriodico.ajustar(this)
        atualizar()
        if (ajustes.conectado) enviar()
    }

    private fun montarTela() {
        val margem = (16 * resources.displayMetrics.density).toInt()
        fun coluna() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun LinearLayout.botao(texto: Int, acao: () -> Unit) = Button(context).also {
            it.setText(texto)
            it.setOnClickListener { acao() }
            addView(it)
        }
        fun LinearLayout.texto(tamanho: Float) = TextView(context).also {
            it.textSize = tamanho
            addView(it)
        }
        fun LinearLayout.campo(dica: Int, tipo: Int) = EditText(context).also {
            it.setHint(dica)
            it.inputType = tipo
            addView(it)
        }

        val raiz = coluna().apply { setPadding(margem, margem, margem, margem) }
        raiz.texto(24f).setText(R.string.app_name)
        raiz.botao(R.string.autorizar) { leitor?.let { pedirPermissao.launch(it.permissoes()) } }
        raiz.botao(R.string.atualizar) { atualizar() }
        compartilhar = raiz.botao(R.string.compartilhar) { enviarResumo() }
        compartilhar.isEnabled = false

        raiz.texto(20f).apply {
            setText(R.string.avisos_titulo)
            setPadding(0, margem, 0, 0)
        }
        avisos = raiz.texto(16f)
        chaveAvisos = raiz.botao(R.string.avisos_ligar) { alternarAvisos() }

        raiz.texto(20f).apply {
            setText(R.string.servidor_titulo)
            setPadding(0, margem, 0, 0)
        }
        situacao = raiz.texto(16f)
        formulario = coluna().also { raiz.addView(it) }
        endereco = formulario.campo(R.string.servidor_endereco, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        senha = formulario.campo(R.string.servidor_senha, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        senha.setAutofillHints(View.AUTOFILL_HINT_PASSWORD)
        formulario.botao(R.string.conectar) { conectar() }
        conexao = coluna().also { raiz.addView(it) }
        conexao.botao(R.string.enviar_agora) { enviar() }
        conexao.botao(R.string.desconectar) { perguntarDesconectar() }
        raiz.botao(R.string.privacidade_botao) { startActivity(Intent(this, PrivacidadeActivity::class.java)) }

        tela = raiz.texto(16f).apply {
            setPadding(0, margem, 0, 0)
            setTextIsSelectable(true)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(raiz)
        })
        mostrarSituacao()
        mostrarAvisos()
    }

    private fun mostrarAvisos() {
        val ligado = vigia.ligado
        chaveAvisos.setText(if (ligado) R.string.avisos_desligar else R.string.avisos_ligar)
        avisos.text = if (!ligado) getString(R.string.avisos_explicacao) else buildList {
            val quando = vigia.verificado
            add(if (quando == 0L) getString(R.string.avisos_aguardando) else getString(R.string.avisos_verificado, dataHora(quando)))
            val faltam = Regras.NOITES_PARA_COMPARAR + Regras.NOITES_SEGUIDAS - vigia.noitesGuardadas
            if (faltam > 0) add(resources.getQuantityString(R.plurals.avisos_noites, faltam, faltam))
            if (autorizadas.isNotEmpty() && PERMISSAO_SEGUNDO_PLANO !in autorizadas) add(getString(R.string.avisos_so_aberto))
            val guardados = vigia.historico
            add(if (guardados.isEmpty()) getString(R.string.avisos_nenhum) else guardados.joinToString("\n\n"))
            add(getString(R.string.avisos_limite))
        }.joinToString("\n\n")
    }

    private fun alternarAvisos() {
        if (vigia.ligado) {
            vigia.desligar()
            EnvioPeriodico.ajustar(this)
            mostrarAvisos()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ligarAvisos()
        }
    }

    private fun ligarAvisos() {
        vigia.ligar()
        EnvioPeriodico.ajustar(this)
        mostrarAvisos()
        lifecycleScope.launch { verificarAvisos() }
    }

    private suspend fun verificarAvisos() {
        try {
            vigia.verificar()
            mostrarAvisos()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            avisos.text = getString(R.string.falhou, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun dataHora(quando: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(quando))

    private fun mostrarSituacao() {
        val conectado = ajustes.conectado
        formulario.isVisible = !conectado
        conexao.isVisible = conectado
        situacao.text = if (!conectado) getString(R.string.desconectado) else buildList {
            add(getString(R.string.conectado_em, ajustes.endereco))
            val quando = ajustes.ultimoEnvio
            add(
                if (quando == 0L) getString(R.string.nenhum_envio)
                else getString(R.string.ultimo_envio, dataHora(quando))
            )
            ajustes.ultimoErro?.let { add(getString(R.string.ultimo_erro, it)) }
            if (autorizadas.isNotEmpty() && PERMISSAO_SEGUNDO_PLANO !in autorizadas) add(getString(R.string.sem_segundo_plano))
        }.joinToString("\n")
    }

    /** Uma tarefa de servidor por vez. O texto mostra o andamento e, se falhar, o motivo. */
    private fun comServidor(andamento: Int, tarefa: suspend () -> Unit) {
        if (servico?.isActive == true) return
        situacao.setText(andamento)
        servico = lifecycleScope.launch {
            try {
                tarefa()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mostrarSituacao()
                situacao.text = getString(R.string.falhou, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun conectar() {
        val destino = Envio.endereco(endereco.text.toString())
        val digitada = senha.text.toString().trim()
        when {
            destino == null -> situacao.setText(R.string.endereco_invalido)
            digitada.isEmpty() -> situacao.setText(R.string.senha_vazia)
            autorizadas.isEmpty() -> situacao.setText(R.string.autorize_antes)
            else -> comServidor(R.string.conectando) {
                ajustes.conectar(destino, Servidor(destino).parear(digitada))
                senha.text.clear()
                EnvioPeriodico.ajustar(this)
                mostrarSituacao()
                situacao.setText(R.string.enviando)
                sincronizar()
            }
        }
    }

    private fun enviar() = comServidor(R.string.enviando) { sincronizar() }

    private suspend fun sincronizar() {
        Sincronizador(this).sincronizar()
        mostrarSituacao()
    }

    private fun perguntarDesconectar() {
        AlertDialog.Builder(this)
            .setTitle(R.string.desconectar)
            .setMessage(R.string.desconectar_pergunta)
            .setPositiveButton(R.string.apagar) { _, _ -> apagar() }
            .setNeutralButton(R.string.so_desconectar) { _, _ ->
                servico?.cancel()
                desconectar()
                mostrarSituacao()
            }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun apagar() {
        servico?.cancel()
        servico = null
        comServidor(R.string.apagando) {
            Sincronizador(this).apagarDoServidor()
            desconectar()
            mostrarSituacao()
            situacao.setText(R.string.apagado)
        }
    }

    private fun desconectar() {
        ajustes.desconectar()
        EnvioPeriodico.ajustar(this)
    }

    private fun atualizar() {
        val leitor = leitor ?: return
        leitura?.cancel()
        compartilhar.isEnabled = false
        leitura = lifecycleScope.launch {
            try {
                autorizadas = leitor.autorizadas()
                if (servico?.isActive != true) mostrarSituacao()
                if (autorizadas.isEmpty()) {
                    tela.setText(R.string.sem_autorizacao)
                    return@launch
                }
                tela.setText(R.string.lendo)
                if (vigia.ligado) verificarAvisos()
                val hoje = LocalDate.now()
                val dias = (0 until DIAS).emParalelo { leitor.dia(hoje.minusDays(it), autorizadas) }
                val tipos = TIPOS.emParalelo { leitor.descrever(it, autorizadas) }
                tela.text = Resumo.texto(dias, tipos)
                compartilhar.isEnabled = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                tela.text = getString(R.string.erro_leitura, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private fun enviarResumo() {
        val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, tela.text.toString())
        startActivity(Intent.createChooser(envio, getString(R.string.compartilhar)))
    }
}
