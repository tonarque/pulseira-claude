package io.github.tonarque.pulseira

import androidx.health.connect.client.records.*
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlin.reflect.KClass

/** Um tipo de dado do Conexão Saúde: como mostrar na tela e como enviar ao servidor. */
class Tipo<T : Record>(
    val nome: String,
    val classe: KClass<T>,
    val horario: (T) -> Instant,
    val valor: (T) -> String,
    private val fuso: (T) -> ZoneOffset?,
    private val amostras: (T) -> Map<String, List<Amostra>>,
) {
    /** Nulo se o registro for de outro tipo. */
    fun converter(registro: Record): List<Registro>? {
        if (!classe.java.isInstance(registro)) return null
        val r = classe.java.cast(registro) ?: return null
        // O Mi Fitness grava o oxigenio sempre com fuso zero. Nesse caso vale o fuso do celular.
        val informado = fuso(r)?.takeIf { it != ZoneOffset.UTC }
        val desvio = (informado ?: ZoneId.systemDefault().rules.getOffset(horario(r))).totalSeconds / 60
        return amostras(r).map { (tipo, lista) ->
            Registro(r.metadata.id, tipo, r.metadata.dataOrigin.packageName.ifEmpty { "desconhecida" }, desvio, Envio.reduzir(lista))
        }
    }
}

private fun n(valor: Double, unidade: String): String =
    String.format(Locale.forLanguageTag("pt-BR"), "%.1f %s", valor, unidade)

private fun um(tipo: String, inicio: Instant, fim: Instant, valor: Double) =
    mapOf(tipo to listOf(Amostra(inicio.toEpochMilli(), fim.toEpochMilli(), valor)))

private fun um(tipo: String, quando: Instant, valor: Double) = um(tipo, quando, quando, valor)

private fun minutos(inicio: Instant, fim: Instant) = Duration.between(inicio, fim).toMinutes()

val TIPOS: List<Tipo<*>> = listOf(
    Tipo("Passos", StepsRecord::class, { it.startTime }, { "${it.count}" }, { it.startZoneOffset },
        { um("passos", it.startTime, it.endTime, it.count.toDouble()) }),
    Tipo("Distância", DistanceRecord::class, { it.startTime }, { n(it.distance.inMeters, "m") }, { it.startZoneOffset },
        { um("distancia", it.startTime, it.endTime, it.distance.inMeters) }),
    Tipo("Andares", FloorsClimbedRecord::class, { it.startTime }, { n(it.floors, "andares") }, { it.startZoneOffset },
        { um("andares", it.startTime, it.endTime, it.floors) }),
    Tipo("Elevação", ElevationGainedRecord::class, { it.startTime }, { n(it.elevation.inMeters, "m") }, { it.startZoneOffset },
        { um("elevacao", it.startTime, it.endTime, it.elevation.inMeters) }),
    Tipo("Calorias ativas", ActiveCaloriesBurnedRecord::class, { it.startTime }, { n(it.energy.inKilocalories, "kcal") }, { it.startZoneOffset },
        { um("calorias_ativas", it.startTime, it.endTime, it.energy.inKilocalories) }),
    Tipo("Calorias totais", TotalCaloriesBurnedRecord::class, { it.startTime }, { n(it.energy.inKilocalories, "kcal") }, { it.startZoneOffset },
        { um("calorias_totais", it.startTime, it.endTime, it.energy.inKilocalories) }),
    Tipo("Exercícios", ExerciseSessionRecord::class, { it.startTime }, { it.title ?: "sessão de exercício" }, { it.startZoneOffset },
        { um("exercicio", it.startTime, it.endTime, minutos(it.startTime, it.endTime).toDouble()) }),
    Tipo("Velocidade", SpeedRecord::class, { it.startTime }, { r ->
        r.samples.lastOrNull()?.let { n(it.speed.inKilometersPerHour, "km/h") } ?: "sem amostras"
    }, { it.startZoneOffset }, { r ->
        mapOf("velocidade" to r.samples.map { s -> s.time.toEpochMilli().let { Amostra(it, it, s.speed.inKilometersPerHour) } })
    }),
    Tipo("Batimentos", HeartRateRecord::class, { it.startTime }, { r ->
        r.samples.lastOrNull()?.let { "${it.beatsPerMinute} bpm" } ?: "sem amostras"
    }, { it.startZoneOffset }, { r ->
        mapOf("batimentos" to r.samples.map { s -> s.time.toEpochMilli().let { Amostra(it, it, s.beatsPerMinute.toDouble()) } })
    }),
    Tipo("Batimento de repouso", RestingHeartRateRecord::class, { it.time }, { "${it.beatsPerMinute} bpm" }, { it.zoneOffset },
        { um("batimento_repouso", it.time, it.beatsPerMinute.toDouble()) }),
    Tipo("Variabilidade cardíaca", HeartRateVariabilityRmssdRecord::class, { it.time }, { n(it.heartRateVariabilityMillis, "ms") }, { it.zoneOffset },
        { um("variabilidade_cardiaca", it.time, it.heartRateVariabilityMillis) }),
    Tipo("Oxigênio no sangue", OxygenSaturationRecord::class, { it.time }, { n(it.percentage.value, "%") }, { it.zoneOffset },
        { um("oxigenio", it.time, it.percentage.value) }),
    Tipo("Respiração", RespiratoryRateRecord::class, { it.time }, { n(it.rate, "por minuto") }, { it.zoneOffset },
        { um("respiracao", it.time, it.rate) }),
    Tipo("Temperatura corporal", BodyTemperatureRecord::class, { it.time }, { n(it.temperature.inCelsius, "°C") }, { it.zoneOffset },
        { um("temperatura", it.time, it.temperature.inCelsius) }),
    Tipo("Sono", SleepSessionRecord::class, { it.startTime }, { Resumo.duracao(minutos(it.startTime, it.endTime)) }, { it.startZoneOffset },
        { um("sono", it.startTime, it.endTime, minutos(it.startTime, it.endTime).toDouble()) }),
    Tipo("Peso", WeightRecord::class, { it.time }, { n(it.weight.inKilograms, "kg") }, { it.zoneOffset },
        { um("peso", it.time, it.weight.inKilograms) }),
    Tipo("Altura", HeightRecord::class, { it.time }, { n(it.height.inMeters * 100, "cm") }, { it.zoneOffset },
        { um("altura", it.time, it.height.inMeters * 100) }),
    Tipo("Gordura corporal", BodyFatRecord::class, { it.time }, { n(it.percentage.value, "%") }, { it.zoneOffset },
        { um("gordura", it.time, it.percentage.value) }),
    Tipo("VO2 máximo", Vo2MaxRecord::class, { it.time }, { n(it.vo2MillilitersPerMinuteKilogram, "ml/min/kg") }, { it.zoneOffset },
        { um("vo2_maximo", it.time, it.vo2MillilitersPerMinuteKilogram) }),
    Tipo("Pressão arterial", BloodPressureRecord::class, { it.time }, {
        "%.0f/%.0f mmHg".format(it.systolic.inMillimetersOfMercury, it.diastolic.inMillimetersOfMercury)
    }, { it.zoneOffset }, {
        um("pressao_sistolica", it.time, it.systolic.inMillimetersOfMercury) + um("pressao_diastolica", it.time, it.diastolic.inMillimetersOfMercury)
    }),
    Tipo("Glicose", BloodGlucoseRecord::class, { it.time }, { n(it.level.inMilligramsPerDeciliter, "mg/dL") }, { it.zoneOffset },
        { um("glicose", it.time, it.level.inMilligramsPerDeciliter) }),
    Tipo("Metabolismo basal", BasalMetabolicRateRecord::class, { it.time }, { n(it.basalMetabolicRate.inKilocaloriesPerDay, "kcal/dia") }, { it.zoneOffset },
        { um("metabolismo_basal", it.time, it.basalMetabolicRate.inKilocaloriesPerDay) }),
)
