package io.github.tonarque.pulseira

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

private const val NOME = "envio"

/** Envia os dados mais ou menos de hora em hora. O Android escolhe o momento para poupar bateria. */
class EnvioPeriodico(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        val ajustes = Ajustes(applicationContext)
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
        fun ligar(contexto: Context) {
            val pedido = PeriodicWorkRequestBuilder<EnvioPeriodico>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(NOME, ExistingPeriodicWorkPolicy.KEEP, pedido)
        }

        fun desligar(contexto: Context) {
            WorkManager.getInstance(contexto).cancelUniqueWork(NOME)
        }
    }
}
