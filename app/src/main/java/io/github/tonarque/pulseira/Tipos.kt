package io.github.tonarque.pulseira

import androidx.health.connect.client.records.*
import java.time.Instant
import java.util.Locale
import kotlin.reflect.KClass

/** Um tipo de dado do Conexão Saúde, com o horário e o valor legível de cada registro. */
class Tipo<T : Record>(
    val nome: String,
    val classe: KClass<T>,
    val horario: (T) -> Instant,
    val valor: (T) -> String,
)

private fun n(valor: Double, unidade: String): String =
    String.format(Locale.forLanguageTag("pt-BR"), "%.1f %s", valor, unidade)

val TIPOS: List<Tipo<*>> = listOf(
    Tipo("Passos", StepsRecord::class, { it.startTime }, { "${it.count}" }),
    Tipo("Distância", DistanceRecord::class, { it.startTime }, { n(it.distance.inMeters, "m") }),
    Tipo("Andares", FloorsClimbedRecord::class, { it.startTime }, { n(it.floors, "andares") }),
    Tipo("Elevação", ElevationGainedRecord::class, { it.startTime }, { n(it.elevation.inMeters, "m") }),
    Tipo("Calorias ativas", ActiveCaloriesBurnedRecord::class, { it.startTime }, { n(it.energy.inKilocalories, "kcal") }),
    Tipo("Calorias totais", TotalCaloriesBurnedRecord::class, { it.startTime }, { n(it.energy.inKilocalories, "kcal") }),
    Tipo("Exercícios", ExerciseSessionRecord::class, { it.startTime }, { it.title ?: "sessão de exercício" }),
    Tipo("Velocidade", SpeedRecord::class, { it.startTime }, { r ->
        r.samples.lastOrNull()?.let { n(it.speed.inKilometersPerHour, "km/h") } ?: "sem amostras"
    }),
    Tipo("Batimentos", HeartRateRecord::class, { it.startTime }, { r ->
        r.samples.lastOrNull()?.let { "${it.beatsPerMinute} bpm" } ?: "sem amostras"
    }),
    Tipo("Batimento de repouso", RestingHeartRateRecord::class, { it.time }, { "${it.beatsPerMinute} bpm" }),
    Tipo("Variabilidade cardíaca", HeartRateVariabilityRmssdRecord::class, { it.time }, { n(it.heartRateVariabilityMillis, "ms") }),
    Tipo("Oxigênio no sangue", OxygenSaturationRecord::class, { it.time }, { n(it.percentage.value, "%") }),
    Tipo("Respiração", RespiratoryRateRecord::class, { it.time }, { n(it.rate, "por minuto") }),
    Tipo("Temperatura corporal", BodyTemperatureRecord::class, { it.time }, { n(it.temperature.inCelsius, "°C") }),
    Tipo("Sono", SleepSessionRecord::class, { it.startTime }, {
        Resumo.duracao(java.time.Duration.between(it.startTime, it.endTime).toMinutes())
    }),
    Tipo("Peso", WeightRecord::class, { it.time }, { n(it.weight.inKilograms, "kg") }),
    Tipo("Altura", HeightRecord::class, { it.time }, { n(it.height.inMeters * 100, "cm") }),
    Tipo("Gordura corporal", BodyFatRecord::class, { it.time }, { n(it.percentage.value, "%") }),
    Tipo("VO2 máximo", Vo2MaxRecord::class, { it.time }, { n(it.vo2MillilitersPerMinuteKilogram, "ml/min/kg") }),
    Tipo("Pressão arterial", BloodPressureRecord::class, { it.time }, {
        "%.0f/%.0f mmHg".format(it.systolic.inMillimetersOfMercury, it.diastolic.inMillimetersOfMercury)
    }),
    Tipo("Glicose", BloodGlucoseRecord::class, { it.time }, { n(it.level.inMilligramsPerDeciliter, "mg/dL") }),
    Tipo("Metabolismo basal", BasalMetabolicRateRecord::class, { it.time }, { n(it.basalMetabolicRate.inKilocaloriesPerDay, "kcal/dia") }),
)
