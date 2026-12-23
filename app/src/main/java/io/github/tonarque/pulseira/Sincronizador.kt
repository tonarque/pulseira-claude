package io.github.tonarque.pulseira

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val DIAS_NA_PRIMEIRA_VEZ = 30L
private const val DIAS_POR_ENVIO = 7L
private const val DIAS_DE_HISTORICO = 365L
private val umPorVez = Mutex()

/** Envia ao servidor o que mudou no Conexão Saúde desde a última vez. */
class Sincronizador(private val contexto: Context) {
    private val ajustes = Ajustes(contexto)
    private val cliente = HealthConnectClient.getOrCreate(contexto)
    private val leitor = Leitor(cliente)

    suspend fun sincronizar() = umPorVez.withLock {
        val endereco = ajustes.endereco ?: return@withLock
        val chave = ajustes.chave() ?: throw RespostaRecusada(401, "Conecte o servidor de novo.")
        val servidor = Servidor(endereco)
        val autorizadas = leitor.autorizadas()
        val tipos = TIPOS.filter { HealthPermission.getReadPermission(it.classe) in autorizadas }
        if (tipos.isEmpty()) throw IllegalStateException("Autorize a leitura dos dados primeiro.")
        val nomes = tipos.map { it.nome }.toSet()

        // Sem marcador, com marcador vencido ou com tipos novos autorizados, le o historico de novo.
        val continuado = ajustes.marcador?.takeIf { ajustes.tiposDoMarcador == nomes }
            ?.let { enviarMudancas(servidor, chave, it) }
        val marcador = continuado ?: run {
            // O marcador vem antes da leitura, para nada escapar entre um e outro.
            val novo = cliente.getChangesToken(ChangesTokenRequest(tipos.map { it.classe }.toSet()))
            val dias = if (PERMISSAO_HISTORICO in autorizadas) DIAS_DE_HISTORICO else DIAS_NA_PRIMEIRA_VEZ
            tipos.forEach { enviarHistorico(servidor, chave, it, Instant.now().minus(Duration.ofDays(dias))) }
            novo
        }

        val hoje = LocalDate.now()
        val quantos = if (continuado == null) DIAS_NA_PRIMEIRA_VEZ else DIAS_POR_ENVIO
        val dias = leitor.dias(hoje.minusDays(quantos - 1), hoje, autorizadas).filter { it.temDados }
        servidor.enviar(chave, Envio.json(dias = dias))
        if (ajustes.enviarCaderno) enviarCaderno(servidor, chave)
        // Se a pessoa desconectou durante o envio, nao recria o estado.
        if (ajustes.conectado) ajustes.registrarEnvio(marcador, nomes)
    }

    /** Manda os últimos 60 dias inteiros, e só quando algo mudou. */
    private suspend fun enviarCaderno(servidor: Servidor, chave: String) {
        val desde = LocalDate.now().minusDays(59).atStartOfDay(ZoneId.systemDefault()).toInstant()
        val corpo = Caderno(contexto).use { Caderno.json(GuardaPerfil(contexto).ler(), it.notas(desde), it.comidas(desde), it.aguas(desde)) }
        if (corpo.hashCode() == ajustes.resumoDoCaderno) return
        servidor.enviarCaderno(chave, corpo)
        ajustes.registrarCaderno(corpo.hashCode())
    }

    suspend fun mudarEnvioDoCaderno(enviar: Boolean) = umPorVez.withLock {
        val endereco = ajustes.endereco ?: return@withLock
        val chave = ajustes.chave() ?: throw RespostaRecusada(401, "Conecte o servidor de novo.")
        val servidor = Servidor(endereco)
        if (enviar) {
            enviarCaderno(servidor, chave)
        } else {
            servidor.apagarCaderno(chave)
        }
        val resumo = ajustes.resumoDoCaderno
        ajustes.mudarCaderno(enviar)
        if (enviar) ajustes.registrarCaderno(resumo)
    }

    /** Espera um envio em andamento terminar, para ele não regravar o que foi apagado. */
    suspend fun apagarDoServidor() = umPorVez.withLock {
        val endereco = ajustes.endereco ?: return@withLock
        val chave = ajustes.chave() ?: throw RespostaRecusada(401, "Conecte o servidor de novo para apagar.")
        Servidor(endereco).apagarTudo(chave)
    }

    /** Devolve o próximo marcador, ou nulo se o atual venceu. */
    private suspend fun enviarMudancas(servidor: Servidor, chave: String, inicial: String): String? {
        var marcador = inicial
        do {
            val r = cliente.getChanges(marcador)
            if (r.changesTokenExpired) return null
            val apagados = r.changes.filterIsInstance<DeletionChange>().map { it.recordId }
            if (apagados.isNotEmpty()) apagados.chunked(Envio.MAX_AMOSTRAS).forEach { servidor.enviar(chave, Envio.json(apagados = it)) }
            enviarRegistros(servidor, chave, r.changes.filterIsInstance<UpsertionChange>().map { it.record })
            marcador = r.nextChangesToken
        } while (r.hasMore)
        return marcador
    }

    private suspend fun <T : Record> enviarHistorico(servidor: Servidor, chave: String, tipo: Tipo<T>, desde: Instant) {
        var pagina: String? = null
        val periodo = TimeRangeFilter.between(desde, Instant.now())
        do {
            val r = cliente.readRecords(ReadRecordsRequest(recordType = tipo.classe, timeRangeFilter = periodo, pageToken = pagina))
            enviarRegistros(servidor, chave, r.records)
            pagina = r.pageToken
        } while (!pagina.isNullOrEmpty())
    }

    private suspend fun enviarRegistros(servidor: Servidor, chave: String, registros: List<Record>) {
        val prontos = registros.flatMap { r -> TIPOS.firstNotNullOfOrNull { it.converter(r) }.orEmpty() }
        Envio.lotes(prontos).forEach { servidor.enviar(chave, Envio.json(registros = it)) }
    }
}
