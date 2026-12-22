package io.github.tonarque.pulseira

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.IOException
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
