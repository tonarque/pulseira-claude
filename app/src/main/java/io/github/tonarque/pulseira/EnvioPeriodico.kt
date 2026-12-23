package io.github.tonarque.pulseira

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

private const val NOME = "envio"

/** Verifica os avisos e envia os dados mais ou menos de hora em hora. O Android escolhe o momento para poupar bateria. */
class EnvioPeriodico(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val ajustes = Ajustes(applicationContext)
        // Os avisos vem primeiro e nao dependem de internet nem do servidor.
        try {
            Vigia(applicationContext).verificar()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sem acesso em segundo plano. A tela mostra quando foi a ultima verificacao.
        }
        try {
            atualizarWidgets()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Os widgets ficam com o ultimo valor e a hora dele.
        }
        if (!ajustes.conectado) return Result.success()
        return try {
            Sincronizador(applicationContext).sincronizar()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ajustes.registrarErro(e.message ?: e.javaClass.simpleName)
            // Falha de rede tenta de novo. Senha trocada ou falta de permissao esperam a pessoa.
            if (e is IOException && e !is RespostaRecusada && runAttemptCount < 3) Result.retry() else Result.success()
        }
    }

    private suspend fun atualizarWidgets() {
        val leitor = Leitor(HealthConnectClient.getOrCreate(applicationContext))
        val hoje = LocalDate.now()
        val autorizadas = leitor.autorizadas()
        Vitrine(applicationContext).guardar(leitor.dias(hoje, hoje, autorizadas).lastOrNull(), leitor.detalhes(hoje, autorizadas))
        Widgets.atualizar(applicationContext)
    }

    companion object {
        /** Liga ou desliga conforme haja algo a fazer: avisos ou servidor. */
        fun ajustar(contexto: Context) {
            val tarefas = WorkManager.getInstance(contexto)
            if (Ajustes(contexto).conectado || Vigia(contexto).ligado) {
                val pedido = PeriodicWorkRequestBuilder<EnvioPeriodico>(1, TimeUnit.HOURS).build()
                tarefas.enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.UPDATE, pedido)
            } else {
                tarefas.cancelUniqueWork(NOME)
            }
        }
    }
}
