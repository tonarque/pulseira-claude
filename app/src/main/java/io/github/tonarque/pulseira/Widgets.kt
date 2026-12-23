package io.github.tonarque.pulseira

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private const val BEBER = "io.github.tonarque.pulseira.BEBER"
private const val COPO_ML = 200

/** Últimos valores lidos, para os widgets não precisarem abrir o Conexão Saúde. */
class Vitrine(contexto: Context) {
    private val dados = contexto.getSharedPreferences("vitrine", Context.MODE_PRIVATE)

    fun guardar(dia: Dia?, detalhe: DiaDetalhado) = dados.edit {
        clear()
        putString("data", detalhe.data.toString())
        detalhe.batimentos.lastOrNull()?.let { putInt("bpm", it.valor.toInt()); putLong("bpm_hora", it.quando.toEpochMilli()) }
        detalhe.oxigenio.lastOrNull()?.let { putInt("o2", it.valor.toInt()); putLong("o2_hora", it.quando.toEpochMilli()) }
        dia?.passos?.let { putLong("passos", it) }
        dia?.sonoMinutos?.let { putLong("sono", it) }
    }

    private val deHoje: Boolean get() = dados.getString("data", null) == LocalDate.now().toString()
    private fun hora(chave: String) = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(dados.getLong(chave, 0)))

    /** Valor e hora. Dados de ontem não aparecem como se fossem de hoje. */
    fun medida(chave: String, unidade: String): Pair<String, String> =
        if (deHoje && dados.contains(chave)) "${dados.getInt(chave, 0)}$unidade" to hora("${chave}_hora") else "–" to "sem dados"

    val passos: String get() = if (deHoje && dados.contains("passos")) Resumo.numero(dados.getLong("passos", 0).toDouble()) else "–"
    val sono: String get() = if (deHoje && dados.contains("sono")) Resumo.duracao(dados.getLong("sono", 0)) else "–"
}

private fun abrir(contexto: Context): PendingIntent =
    PendingIntent.getActivity(contexto, 1, Intent(contexto, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

class WidgetSaude : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gerente: AppWidgetManager, ids: IntArray) = gerente.updateAppWidget(ids, vista(contexto))

    companion object {
        fun vista(contexto: Context): RemoteViews {
            val v = Vitrine(contexto)
            val (bpm, bpmHora) = v.medida("bpm", "")
            val (o2, o2Hora) = v.medida("o2", "%")
            return RemoteViews(contexto.packageName, R.layout.widget_saude).apply {
                setTextViewText(R.id.bpm, bpm)
                setTextViewText(R.id.bpm_hora, bpmHora)
                setTextViewText(R.id.oxigenio, o2)
                setTextViewText(R.id.oxigenio_hora, o2Hora)
                setTextViewText(R.id.passos, v.passos)
                setTextViewText(R.id.sono, v.sono)
                setOnClickPendingIntent(R.id.fundo, abrir(contexto))
            }
        }
    }
}

class WidgetComida : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gerente: AppWidgetManager, ids: IntArray) = gerente.updateAppWidget(ids, vista(contexto))

    override fun onReceive(contexto: Context, intent: Intent) {
        if (intent.action == BEBER) {
            Caderno(contexto).use { it.gravar(Agua(UUID.randomUUID().toString(), Instant.now(), COPO_ML)) }
            Widgets.atualizar(contexto)
        } else {
            super.onReceive(contexto, intent)
        }
    }

    companion object {
        fun vista(contexto: Context): RemoteViews {
            val hoje = LocalDate.now()
            val inicio = hoje.atStartOfDay(ZoneId.systemDefault()).toInstant()
            val meta = Nutricao.meta(GuardaPerfil(contexto).ler(), hoje.year)
            val dia = Caderno(contexto).use { Nutricao.dia(hoje, it.comidas(inicio), it.aguas(inicio)) }
            val beber = PendingIntent.getBroadcast(contexto, 2, Intent(contexto, WidgetComida::class.java).setAction(BEBER), PendingIntent.FLAG_IMMUTABLE)
            return RemoteViews(contexto.packageName, R.layout.widget_comida).apply {
                setTextViewText(R.id.kcal, if (meta.esconderCalorias) contexto.getString(R.string.widget_refeicoes, dia.refeicoes) else Resumo.numero(dia.total.kcal))
                setTextViewText(R.id.kcal_meta, when {
                    meta.esconderCalorias -> ""
                    meta.kcal != null -> contexto.getString(R.string.widget_de_kcal, Resumo.numero(meta.kcal.toDouble()))
                    else -> contexto.getString(R.string.widget_kcal)
                })
                setViewVisibility(R.id.barra, if (meta.kcal != null) View.VISIBLE else View.GONE)
                setProgressBar(R.id.barra, 100, meta.kcal?.let { (dia.total.kcal * 100 / it).toInt().coerceAtMost(100) } ?: 0, false)
                setTextViewText(R.id.frutas, contexto.getString(R.string.widget_frutas, dia.frutasVerduras))
                setTextViewText(R.id.agua, contexto.getString(R.string.widget_agua, Resumo.numero(dia.aguaMl.toDouble())))
                setOnClickPendingIntent(R.id.beber, beber)
                setOnClickPendingIntent(R.id.fundo, abrir(contexto))
            }
        }
    }
}

object Widgets {
    fun atualizar(contexto: Context) {
        val gerente = AppWidgetManager.getInstance(contexto) ?: return
        gerente.updateAppWidget(ComponentName(contexto, WidgetSaude::class.java), WidgetSaude.vista(contexto))
        gerente.updateAppWidget(ComponentName(contexto, WidgetComida::class.java), WidgetComida.vista(contexto))
    }
}
