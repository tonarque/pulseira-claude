package io.github.tonarque.pulseira

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.reflect.KClass
import kotlinx.coroutines.CancellationException

const val PERMISSAO_HISTORICO = "android.permission.health.READ_HEALTH_DATA_HISTORY"
const val PERMISSAO_SEGUNDO_PLANO = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
private const val EMPATES = 20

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

    /** Totais do dia. O agregado do Conexão Saúde evita somar em dobro celular e pulseira. */
    suspend fun dia(data: LocalDate, autorizadas: Set<String>): Dia {
        val inicio = data.atStartOfDay(fuso).toInstant()
        val fim = data.plusDays(1).atStartOfDay(fuso).toInstant()

        val metricas = mutableSetOf<AggregateMetric<*>>()
        if (pode(StepsRecord::class, autorizadas)) metricas += StepsRecord.COUNT_TOTAL
        if (pode(HeartRateRecord::class, autorizadas)) {
            metricas += HeartRateRecord.BPM_MIN
            metricas += HeartRateRecord.BPM_AVG
            metricas += HeartRateRecord.BPM_MAX
        }
        val totais = if (metricas.isEmpty()) null else
            cliente.aggregate(AggregateRequest(metricas, TimeRangeFilter.between(inicio, fim)))

        // Sono conta de meio-dia a meio-dia, para a noite inteira cair no dia em que a pessoa acordou.
        val sono = if (!pode(SleepSessionRecord::class, autorizadas)) null else {
            val meioDia = data.atTime(12, 0).atZone(fuso)
            cliente.aggregate(
                AggregateRequest(
                    setOf(SleepSessionRecord.SLEEP_DURATION_TOTAL),
                    TimeRangeFilter.between(meioDia.minusDays(1).toInstant(), meioDia.toInstant()),
                )
            )[SleepSessionRecord.SLEEP_DURATION_TOTAL]
        }

        val oxigenio = if (pode(OxygenSaturationRecord::class, autorizadas)) oxigenio(inicio, fim) else emptyList()

        return Dia(
            data = data,
            passos = totais?.get(StepsRecord.COUNT_TOTAL),
            bpmMin = totais?.get(HeartRateRecord.BPM_MIN),
            bpmMedio = totais?.get(HeartRateRecord.BPM_AVG),
            bpmMax = totais?.get(HeartRateRecord.BPM_MAX),
            oxigenioMin = oxigenio.minOrNull(),
            oxigenioMedio = if (oxigenio.isEmpty()) null else oxigenio.average(),
            sonoMinutos = sono?.toMinutes(),
        )
    }

    private suspend fun oxigenio(inicio: Instant, fim: Instant): List<Double> {
        val valores = mutableListOf<Double>()
        var pagina: String? = null
        do {
            val r = cliente.readRecords(
                ReadRecordsRequest(
                    recordType = OxygenSaturationRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(inicio, fim),
                    pageToken = pagina,
                )
            )
            r.records.forEach { valores += it.percentage.value }
            pagina = r.pageToken
        } while (!pagina.isNullOrEmpty())
        return valores
    }
}
