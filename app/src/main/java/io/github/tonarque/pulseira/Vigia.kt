package io.github.tonarque.pulseira

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CANAL = "avisos"
private const val GUARDADOS = 10
private const val SEPARADOR = "\u001E"
private const val DIAS_DE_SONO = 35L
private const val CASO_BATIMENTO = "batimento"
private const val CASO_OXIGENIO = "oxigenio"
private const val CASO_SONO = "sono"
private val JANELA: Duration = Duration.ofHours(24)
private val DESCANSO_ENTRE_AVISOS: Duration = Duration.ofHours(12)
private val umaPorVez = Mutex()

/** Compara as medidas com as regras e avisa. Roda no celular, sem internet e sem servidor. */
class Vigia(private val contexto: Context) {
    private val dados = contexto.getSharedPreferences("avisos", Context.MODE_PRIVATE)
    private val fuso = ZoneId.systemDefault()

    val ligado: Boolean get() = dados.getBoolean("ligado", false)

    /** Do mais novo para o mais antigo. */
    val historico: List<String> get() = dados.getString("historico", null)?.split(SEPARADOR).orEmpty()

    fun ligar() {
        dados.edit { putBoolean("ligado", true) }
        notificar(0, contexto.getString(R.string.avisos_ligados), contexto.getString(R.string.avisos_ligados_texto))
    }

    /** Desligar tambem apaga os avisos guardados. */
    fun desligar() = dados.edit { clear() }

    suspend fun verificar() = umaPorVez.withLock {
        if (!ligado) return@withLock
        val leitor = Leitor(HealthConnectClient.getOrCreate(contexto))
        val autorizadas = leitor.autorizadas()
        val agora = Instant.now()
        val desde = agora - JANELA

        val batimentos = leitor.batimentos(desde, agora, autorizadas)
        if (batimentos.count { it.valor > Regras.BPM_ALTO } > 0) {
            Regras.batimentoParado(batimentos, leitor.blocos(desde, agora, autorizadas))?.let {
                avisar(CASO_BATIMENTO, it.fim, R.string.aviso_batimento, contexto.getString(R.string.aviso_batimento_texto, it.medio, hora(it.inicio), hora(it.fim), it.medidas))
            }
        }
        Regras.oxigenioBaixo(leitor.oxigenioEm(desde, agora, autorizadas))?.let {
            avisar(CASO_OXIGENIO, it.fim, R.string.aviso_oxigenio, contexto.getString(R.string.aviso_oxigenio_texto, it.menor, it.medidas, hora(it.inicio), hora(it.fim)))
        }
        val noites = leitor.noites(LocalDate.now(), DIAS_DE_SONO, autorizadas)
        Regras.sonoAcelerado(noites)?.let {
            avisar(CASO_SONO, it.noite.atStartOfDay(fuso).toInstant(), R.string.aviso_sono, contexto.getString(R.string.aviso_sono_texto, it.medio, it.normal))
        }
        dados.edit {
            putLong("verificado", agora.toEpochMilli())
            putInt("noites", noites.size)
        }
    }

    val verificado: Long get() = dados.getLong("verificado", 0)
    val noitesGuardadas: Int get() = dados.getInt("noites", 0)

    private fun hora(quando: Instant) = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(fuso).format(quando)

    /** O mesmo assunto só avisa de novo se o caso for novo e 12 horas depois do anterior. */
    private fun avisar(caso: String, quando: Instant, titulo: Int, texto: String) {
        val anterior = Instant.ofEpochMilli(dados.getLong(caso, 0))
        if (quando < anterior + DESCANSO_ENTRE_AVISOS) return
        val nome = contexto.getString(titulo)
        dados.edit {
            putLong(caso, quando.toEpochMilli())
            putString("historico", (listOf("$nome\n$texto") + historico).take(GUARDADOS).joinToString(SEPARADOR))
        }
        notificar(caso.hashCode(), nome, texto)
    }

    private fun notificar(id: Int, titulo: String, texto: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        contexto.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, contexto.getString(R.string.canal_avisos), NotificationManager.IMPORTANCE_HIGH)
        )
        val abrir = PendingIntent.getActivity(contexto, 0, Intent(contexto, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun base() = NotificationCompat.Builder(contexto, CANAL).setSmallIcon(R.drawable.ic_aviso)
        // Na tela bloqueada aparece so que ha um aviso, sem o dado de saude.
        val publica = base().setContentTitle(contexto.getString(R.string.aviso_discreto)).build()
        NotificationManagerCompat.from(contexto).notify(
            id,
            base().setContentTitle(titulo).setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publica)
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build()
        )
    }
}
