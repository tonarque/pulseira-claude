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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

private const val CANAL = "medico"
private const val CANAL_ANTIGO = "avisos"
private const val GUARDADOS = 20
private const val DIAS_DE_SONO = 35L
private val JANELA: Duration = Duration.ofDays(7)
private val umaPorVez = Mutex()

/** Compara as medidas com as regras e avisa. Roda no celular, sem internet e sem servidor. */
class Vigia(private val contexto: Context) {
    private val dados = contexto.getSharedPreferences("avisos", Context.MODE_PRIVATE)

    val ligado: Boolean get() = dados.getBoolean("ligado", false)

    fun estado() = EstadoAvisos(ligado, dados.getLong("verificado", 0), dados.getInt("noites", 0), lista())

    fun ligar() = dados.edit { putBoolean("ligado", true) }

    /** Desligar tambem apaga os avisos guardados. */
    fun desligar() = dados.edit { clear() }

    /** Para conferir se chega ao celular e à pulseira. */
    fun testar() = notificar(0, "Teste do Pulseira Claude", "Se você leu isto na pulseira, os avisos vão chegar nela.")

    suspend fun verificar() = umaPorVez.withLock {
        if (!ligado) return@withLock
        val leitor = Leitor(HealthConnectClient.getOrCreate(contexto))
        val autorizadas = leitor.autorizadas()
        val agora = Instant.now()
        val desde = agora - JANELA
        val noites = leitor.noites(LocalDate.now(), DIAS_DE_SONO, autorizadas)
        val batimentos = leitor.batimentos(desde, agora, autorizadas)
        val oxigenio = leitor.oxigenioEm(desde, agora, autorizadas)
        // Treinos anotados no diario tambem explicam batimentos altos.
        val treinos = Caderno(contexto).use { c -> c.notas(desde).filter { it.tipo.grupo == Grupo.ATIVIDADE } }
        val ultima = (batimentos + oxigenio).maxOfOrNull { it.quando }
        Avisos.pulseiraCalada(ultima, agora, ZoneId.systemDefault())?.let(::avisar)
        Avisos.avaliar(
            batimentos = batimentos,
            blocos = leitor.blocos(desde, agora, autorizadas).map { b ->
                if (treinos.any { it.inicio < b.inicio + Regras.BLOCO && it.fim > b.inicio }) b.copy(exercicio = true) else b
            },
            oxigenio = oxigenio,
            noites = noites,
            agora = agora,
            fuso = ZoneId.systemDefault(),
            limites = GuardaPerfil(contexto).ler().limites,
        ).forEach(::avisar)
        dados.edit {
            putLong("verificado", agora.toEpochMilli())
            putInt("noites", noites.size)
        }
    }

    private fun avisar(alerta: Alerta) {
        val aviso = alerta.aviso
        val chave = "ultimo_${alerta.assunto}"
        val anterior = dados.getLong(chave, 0)
        if (anterior != 0L && aviso.quando < Instant.ofEpochMilli(anterior) + Avisos.descanso(aviso.nivel)) return
        dados.edit {
            putLong(chave, aviso.quando.toEpochMilli())
            putString("lista", JSONArray((listOf(aviso) + lista()).take(GUARDADOS).map(::json)).toString())
        }
        // So interrompe a pessoa quando o caso pede medico ou quando os avisos pararam de funcionar.
        if (aviso.nivel != Nivel.ACOMPANHAR) notificar(alerta.assunto.hashCode(), aviso.titulo, aviso.texto)
    }

    private fun json(a: Aviso) = JSONObject().put("nivel", a.nivel.name).put("titulo", a.titulo).put("texto", a.texto).put("quando", a.quando.toEpochMilli())

    private fun lista(): List<Aviso> = runCatching {
        val l = JSONArray(dados.getString("lista", "[]"))
        List(l.length()) { i ->
            l.getJSONObject(i).let { Aviso(Nivel.valueOf(it.getString("nivel")), it.getString("titulo"), it.getString("texto"), Instant.ofEpochMilli(it.getLong("quando"))) }
        }
    }.getOrDefault(emptyList())

    private fun notificar(id: Int, titulo: String, texto: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        contexto.getSystemService(NotificationManager::class.java).apply {
            deleteNotificationChannel(CANAL_ANTIGO)
            createNotificationChannel(NotificationChannel(CANAL, "Avisos que pedem médico", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        }
        val abrir = PendingIntent.getActivity(contexto, 0, Intent(contexto, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun base() = NotificationCompat.Builder(contexto, CANAL).setSmallIcon(R.drawable.ic_pulso)
        // Na tela bloqueada aparece so que ha um aviso, sem o dado de saude.
        val publica = base().setContentTitle("Há um novo aviso para você ver").build()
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
