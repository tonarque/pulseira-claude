package io.github.tonarque.pulseira

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 30 dias e os 30 anteriores, para comparar. */
private const val DIAS_CARREGADOS = 60L

/** Guarda o estado das telas e faz o trabalho pedido por elas. */
class Central(app: Application) : AndroidViewModel(app) {
    private val contexto: Context get() = getApplication()
    private val ajustes = Ajustes(app)
    private val vigia = Vigia(app)
    private val preferencias = app.getSharedPreferences("preferencias", Context.MODE_PRIVATE)
    private val leitor: Leitor? =
        if (HealthConnectClient.getSdkStatus(app) == HealthConnectClient.SDK_AVAILABLE) Leitor(HealthConnectClient.getOrCreate(app)) else null
    private var leitura: Job? = null
    private var servico: Job? = null

    var estado by mutableStateOf(
        Estado(disponivel = leitor != null, carregando = leitor != null, meta = preferencias.getInt("meta", 7000), servidor = servidor(), avisos = vigia.estado())
    )
        private set

    init {
        EnvioPeriodico.ajustar(app)
        atualizar()
        if (ajustes.conectado) enviar()
    }

    val permissoes: Set<String> get() = leitor?.permissoes().orEmpty()

    fun atualizar() {
        val leitor = leitor ?: return
        leitura?.cancel()
        estado = estado.copy(carregando = true, erro = null)
        leitura = viewModelScope.launch {
            try {
                val autorizadas = leitor.autorizadas()
                val hoje = LocalDate.now()
                if (autorizadas.isEmpty()) {
                    estado = estado.copy(carregando = false, autorizado = false, hoje = hoje, dias = emptyList(), diaDeHoje = null)
                    return@launch
                }
                coroutineScope {
                    val dias = async { leitor.dias(hoje.minusDays(DIAS_CARREGADOS - 1), hoje, autorizadas) }
                    val detalhe = async { leitor.detalhes(hoje, autorizadas) }
                    estado = estado.copy(
                        autorizado = true, hoje = hoje, dias = dias.await(), diaDeHoje = detalhe.await(),
                        segundoPlano = PERMISSAO_SEGUNDO_PLANO in autorizadas, carregando = false,
                    )
                }
                vigia.verificar()
                estado = estado.copy(avisos = vigia.estado())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                estado = estado.copy(carregando = false, erro = motivo(e))
            }
        }
    }

    suspend fun detalhes(data: LocalDate): DiaDetalhado? = try {
        leitor?.let { it.detalhes(data, it.autorizadas()) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    fun mudarMeta(meta: Int) {
        preferencias.edit { putInt("meta", meta) }
        estado = estado.copy(meta = meta)
    }

    fun ligarAvisos() {
        vigia.ligar()
        vigia.testar()
        EnvioPeriodico.ajustar(contexto)
        estado = estado.copy(avisos = vigia.estado())
        atualizar()
    }

    fun desligarAvisos() {
        vigia.desligar()
        EnvioPeriodico.ajustar(contexto)
        estado = estado.copy(avisos = vigia.estado())
    }

    fun testarAviso() = vigia.testar()

    fun conectar(endereco: String, senha: String) {
        val destino = Envio.endereco(endereco)
        when {
            destino == null -> falhaNoServidor("Confira o endereço. Ele precisa começar com https://")
            senha.isBlank() -> falhaNoServidor("Digite a senha do servidor.")
            !estado.autorizado -> falhaNoServidor("Autorize a leitura dos dados antes de conectar.")
            else -> comServidor("Conectando…") {
                ajustes.conectar(destino, Servidor(destino).parear(senha.trim()))
                EnvioPeriodico.ajustar(contexto)
                estado = estado.copy(servidor = servidor().copy(andamento = "Enviando os dados…"))
                Sincronizador(contexto).sincronizar()
            }
        }
    }

    fun enviar() = comServidor("Enviando os dados…") { Sincronizador(contexto).sincronizar() }

    fun desconectar(apagar: Boolean) {
        servico?.cancel()
        servico = null
        if (apagar) comServidor("Apagando os dados do servidor…") {
            Sincronizador(contexto).apagarDoServidor()
            esquecerServidor()
        } else {
            esquecerServidor()
            estado = estado.copy(servidor = servidor())
        }
    }

    private fun esquecerServidor() {
        ajustes.desconectar()
        EnvioPeriodico.ajustar(contexto)
    }

    private fun comServidor(andamento: String, tarefa: suspend () -> Unit) {
        if (servico?.isActive == true) return
        estado = estado.copy(servidor = servidor().copy(andamento = andamento, erro = null))
        servico = viewModelScope.launch {
            try {
                tarefa()
                estado = estado.copy(servidor = servidor())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                falhaNoServidor(motivo(e))
            }
        }
    }

    private fun falhaNoServidor(texto: String) {
        estado = estado.copy(servidor = servidor().copy(erro = texto))
    }

    private fun servidor() = EstadoServidor(ajustes.endereco, ajustes.conectado, ajustes.ultimoEnvio, ajustes.ultimoErro)

    private fun motivo(e: Exception) = e.message ?: e.javaClass.simpleName

    /** Gera o PDF numa pasta temporária do app e devolve o pedido de compartilhar. */
    suspend fun relatorio(quantos: Int): Intent? = try {
        val arquivo = withContext(Dispatchers.IO) {
            val pasta = File(contexto.cacheDir, "relatorios")
            pasta.deleteRecursively()
            pasta.mkdirs()
            File(pasta, "Relatorio da pulseira ${estado.hoje}.pdf").also { Relatorio(estado.dias, estado.avisos.lista, estado.hoje, quantos).gravar(it) }
        }
        val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.arquivos", arquivo)
        Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = android.content.ClipData.newRawUri("Relatório", uri) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        estado = estado.copy(erro = "Não foi possível gerar o PDF: ${motivo(e)}")
        null
    }
}
