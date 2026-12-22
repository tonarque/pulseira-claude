package io.github.tonarque.pulseira

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.reflect.KClass
import kotlinx.coroutines.CancellationException

const val PERMISSAO_HISTORICO = "android.permission.health.READ_HEALTH_DATA_HISTORY"
const val PERMISSAO_SEGUNDO_PLANO = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
private const val EMPATES = 20
private val SONO_MINIMO: Duration = Duration.ofHours(3)

class Leitor(private val cliente: HealthConnectClient) {
    private val fuso = ZoneId.systemDefault()
    private val formato = DateTimeFormatter.ofPattern("dd/MM/yy HH:mm").withZone(fuso)

    fun permissoes(): Set<String> {
        val lista = TIPOS.map { HealthPermission.getReadPermission(it.classe) }.toMutableSet()
        if (existe(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY)) lista += PERMISSAO_HISTORICO
        if (existe(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND)) lista += PERMISSAO_SEGUNDO_PLANO
        return lista
    }

    private fun existe(recurso: Int) =
        cliente.features.getFeatureStatus(recurso) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    suspend fun autorizadas(): Set<String> = cliente.permissionController.getGrantedPermissions()

    private fun pode(classe: KClass<out Record>, autorizadas: Set<String>) =
        HealthPermission.getReadPermission(classe) in autorizadas

    /** Diz o que chega de cada tipo: primeiro registro, último registro, valor e app de origem. */
    suspend fun <T : Record> descrever(tipo: Tipo<T>, autorizadas: Set<String>): String {
        if (!pode(tipo.classe, autorizadas)) return "${tipo.nome}: não autorizado"
        return try {
            val ultimo = ponta(tipo, maisAntigo = false)
                ?: return "${tipo.nome}: nenhum dado recebido"
            val primeiro = ponta(tipo, maisAntigo = true) ?: ultimo
            "${tipo.nome}: último ${tipo.valor(ultimo)} em ${formato.format(tipo.horario(ultimo))}, " +
                "desde ${formato.format(tipo.horario(primeiro))} (${ultimo.metadata.dataOrigin.packageName})"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "${tipo.nome}: erro ao ler (${e.message ?: e.javaClass.simpleName})"
        }
    }

    private suspend fun <T : Record> ponta(tipo: Tipo<T>, maisAntigo: Boolean): T? {
        val registros = cliente.readRecords(
            ReadRecordsRequest(
                recordType = tipo.classe,
                timeRangeFilter = TimeRangeFilter.between(Instant.EPOCH, Instant.now()),
                ascendingOrder = maisAntigo,
                pageSize = if (maisAntigo) 1 else EMPATES,
            )
        ).records
        // O mesmo sono pode chegar parcial e depois completo, com o mesmo inicio. Vale o mais novo.
        return if (maisAntigo) registros.firstOrNull()
        else registros.maxWithOrNull(compareBy<T> { tipo.horario(it) }.thenBy { it.metadata.lastModifiedTime })
    }

    /**
     * Totais de cada dia, sem pular nenhum. O agregado do Conexão Saúde evita somar em dobro
     * celular e pulseira, e um único pedido cobre o período inteiro.
     */
    suspend fun dias(de: LocalDate, ate: LocalDate, autorizadas: Set<String>): List<Dia> {
        val metricas = buildSet<AggregateMetric<*>> {
            if (pode(StepsRecord::class, autorizadas)) add(StepsRecord.COUNT_TOTAL)
            if (pode(DistanceRecord::class, autorizadas)) add(DistanceRecord.DISTANCE_TOTAL)
            if (pode(ActiveCaloriesBurnedRecord::class, autorizadas)) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (pode(HeartRateRecord::class, autorizadas)) addAll(listOf(HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX))
        }
        val totais = porDia(metricas, de.atStartOfDay(), ate.plusDays(1).atStartOfDay()) { it.toLocalDate() }
        // Sono conta de meio-dia a meio-dia, para a noite inteira cair no dia em que a pessoa acordou.
        val sonos = if (!pode(SleepSessionRecord::class, autorizadas)) emptyMap()
        else porDia(setOf(SleepSessionRecord.SLEEP_DURATION_TOTAL), de.minusDays(1).atTime(12, 0), ate.atTime(12, 0)) { it.toLocalDate().plusDays(1) }
        val oxigenio = oxigenioEm(de.atStartOfDay(fuso).toInstant(), ate.plusDays(1).atStartOfDay(fuso).toInstant(), autorizadas)
            .groupBy({ it.quando.atZone(fuso).toLocalDate() }, { it.valor })

        return generateSequence(de) { it.plusDays(1) }.takeWhile { it <= ate }.map { data ->
            val t = totais[data]
            Dia(
                data = data,
                passos = t?.get(StepsRecord.COUNT_TOTAL),
                bpmMin = t?.get(HeartRateRecord.BPM_MIN),
                bpmMedio = t?.get(HeartRateRecord.BPM_AVG),
                bpmMax = t?.get(HeartRateRecord.BPM_MAX),
                oxigenioMin = oxigenio[data]?.min(),
                oxigenioMedio = oxigenio[data]?.average(),
                sonoMinutos = sonos[data]?.get(SleepSessionRecord.SLEEP_DURATION_TOTAL)?.toMinutes(),
                distanciaMetros = t?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters,
                caloriasAtivas = t?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories,
            )
        }.toList()
    }

    private suspend fun porDia(metricas: Set<AggregateMetric<*>>, de: LocalDateTime, ate: LocalDateTime, dia: (LocalDateTime) -> LocalDate): Map<LocalDate, AggregationResult> =
        if (metricas.isEmpty()) emptyMap()
        else cliente.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metricas, TimeRangeFilter.between(de, ate), Period.ofDays(1)))
            .associate { dia(it.startTime) to it.result }

    private suspend fun passosPor(fatia: Duration, inicio: Instant, fim: Instant): Map<Instant, Long> =
        cliente.aggregateGroupByDuration(AggregateGroupByDurationRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(inicio, fim), fatia))
            .mapNotNull { g -> g.result[StepsRecord.COUNT_TOTAL]?.let { g.startTime to it } }.toMap()

    /** As medidas uma a uma de um dia, para os gráficos. */
    suspend fun detalhes(data: LocalDate, autorizadas: Set<String>): DiaDetalhado {
        val inicio = data.atStartOfDay(fuso).toInstant()
        val fim = data.plusDays(1).atStartOfDay(fuso).toInstant()
        val porHora = if (pode(StepsRecord::class, autorizadas)) passosPor(Duration.ofHours(1), inicio, fim) else emptyMap()
        return DiaDetalhado(
            data = data,
            batimentos = batimentos(inicio, fim, autorizadas).sortedBy { it.quando },
            oxigenio = oxigenioEm(inicio, fim, autorizadas).sortedBy { it.quando },
            passosPorHora = List(24) { h -> porHora[inicio + Duration.ofHours(h.toLong())] },
            sono = sonoDe(data, autorizadas),
        )
    }

    /** O maior sono que terminou no dia. */
    private suspend fun sonoDe(data: LocalDate, autorizadas: Set<String>): Sono? {
        if (!pode(SleepSessionRecord::class, autorizadas)) return null
        val r = todos(SleepSessionRecord::class, data.minusDays(1).atTime(12, 0).atZone(fuso).toInstant(), data.plusDays(1).atStartOfDay(fuso).toInstant())
            .filter { it.endTime.atZone(fuso).toLocalDate() == data }
            .maxByOrNull { Duration.between(it.startTime, it.endTime) } ?: return null
        return Sono(r.startTime, r.endTime, r.stages.sortedBy { it.startTime }.mapNotNull { e ->
            val tipo = when (e.stage) {
                SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> TipoEtapa.ACORDADO
                SleepSessionRecord.STAGE_TYPE_REM -> TipoEtapa.REM
                SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_SLEEPING -> TipoEtapa.LEVE
                SleepSessionRecord.STAGE_TYPE_DEEP -> TipoEtapa.PROFUNDO
                else -> null
            }
            tipo?.let { Etapa(e.startTime, e.endTime, it) }
        })
    }

    private suspend fun <T : Record> todos(classe: KClass<T>, inicio: Instant, fim: Instant): List<T> {
        val registros = mutableListOf<T>()
        var pagina: String? = null
        do {
            val r = cliente.readRecords(ReadRecordsRequest(recordType = classe, timeRangeFilter = TimeRangeFilter.between(inicio, fim), pageToken = pagina))
            registros += r.records
            pagina = r.pageToken
        } while (!pagina.isNullOrEmpty())
        return registros
    }

    suspend fun batimentos(inicio: Instant, fim: Instant, autorizadas: Set<String>): List<Leitura> =
        if (!pode(HeartRateRecord::class, autorizadas)) emptyList()
        else todos(HeartRateRecord::class, inicio, fim).flatMap { r -> r.samples.map { Leitura(it.time, it.beatsPerMinute.toDouble()) } }
            .filter { it.quando in inicio..fim }

    suspend fun oxigenioEm(inicio: Instant, fim: Instant, autorizadas: Set<String>): List<Leitura> =
        if (!pode(OxygenSaturationRecord::class, autorizadas)) emptyList()
        else todos(OxygenSaturationRecord::class, inicio, fim).map { Leitura(it.time, it.percentage.value) }

    /**
     * Passos de cada meia hora. Vazio sem permissão de passos, porque sem eles não dá para saber
     * se a pessoa estava parada.
     */
    suspend fun blocos(inicio: Instant, fim: Instant, autorizadas: Set<String>): List<Bloco> {
        if (!pode(StepsRecord::class, autorizadas)) return emptyList()
        val meia = Regras.BLOCO.toMillis()
        val primeiro = Instant.ofEpochMilli(inicio.toEpochMilli() / meia * meia)
        val exercicios = if (pode(ExerciseSessionRecord::class, autorizadas)) todos(ExerciseSessionRecord::class, primeiro, fim) else emptyList()
        val passos = passosPor(Regras.BLOCO, primeiro, fim)
        return generateSequence(primeiro) { it + Regras.BLOCO }.takeWhile { it < fim }.map { b ->
            Bloco(b, passos[b], exercicios.any { it.startTime < b + Regras.BLOCO && it.endTime > b })
        }.toList()
    }

    /** Média de batimentos do maior sono de cada dia, com pelo menos 3 horas. */
    suspend fun noites(hoje: LocalDate, dias: Long, autorizadas: Set<String>): List<Noite> {
        if (!pode(SleepSessionRecord::class, autorizadas) || !pode(HeartRateRecord::class, autorizadas)) return emptyList()
        val sonos = todos(SleepSessionRecord::class, hoje.minusDays(dias).atStartOfDay(fuso).toInstant(), Instant.now())
        return sonos.filter { Duration.between(it.startTime, it.endTime) >= SONO_MINIMO }
            .groupBy { it.endTime.atZone(fuso).toLocalDate() }
            .mapNotNull { (dia, doDia) ->
                val maior = doDia.maxBy { Duration.between(it.startTime, it.endTime) }
                val media = cliente.aggregate(AggregateRequest(setOf(HeartRateRecord.BPM_AVG), TimeRangeFilter.between(maior.startTime, maior.endTime)))[HeartRateRecord.BPM_AVG]
                media?.let { Noite(dia, it.toDouble()) }
            }
    }
}
