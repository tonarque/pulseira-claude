package io.github.tonarque.pulseira

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class Grupo(val nome: String) { ATIVIDADE("Atividades"), DIA("No dia"), SINTOMA("Sintomas") }

/** Como a pessoa informa o valor: arrastando minutos, intensidade de 1 a 5, ou só marcando. */
enum class Medida { MINUTOS, INTENSIDADE, NENHUMA }

enum class TipoNota(val nome: String, val emoji: String, val grupo: Grupo, val medida: Medida) {
    CAMINHADA("Caminhada", "🚶", Grupo.ATIVIDADE, Medida.MINUTOS),
    CORRIDA("Corrida", "🏃", Grupo.ATIVIDADE, Medida.MINUTOS),
    TREINO("Treino", "🏋️", Grupo.ATIVIDADE, Medida.MINUTOS),
    BICICLETA("Bicicleta", "🚴", Grupo.ATIVIDADE, Medida.MINUTOS),
    ESPORTE("Esporte", "⚽", Grupo.ATIVIDADE, Medida.MINUTOS),
    CASA("Faxina", "🧹", Grupo.ATIVIDADE, Medida.MINUTOS),
    CAFE("Café", "☕", Grupo.DIA, Medida.NENHUMA),
    ALCOOL("Bebida alcoólica", "🍺", Grupo.DIA, Medida.NENHUMA),
    REMEDIO("Remédio", "💊", Grupo.DIA, Medida.NENHUMA),
    SONECA("Soneca", "😴", Grupo.DIA, Medida.MINUTOS),
    RELAXAR("Relaxamento", "🧘", Grupo.DIA, Medida.MINUTOS),
    ESTRESSE("Estresse", "😣", Grupo.DIA, Medida.INTENSIDADE),
    CANSACO("Cansaço", "🥱", Grupo.SINTOMA, Medida.INTENSIDADE),
    CABECA("Dor de cabeça", "🤕", Grupo.SINTOMA, Medida.INTENSIDADE),
    TONTURA("Tontura", "💫", Grupo.SINTOMA, Medida.INTENSIDADE),
    PALPITACAO("Coração acelerado", "💓", Grupo.SINTOMA, Medida.INTENSIDADE),
    FEBRE("Febre", "🤒", Grupo.SINTOMA, Medida.INTENSIDADE),
    ENJOO("Enjoo", "🤢", Grupo.SINTOMA, Medida.INTENSIDADE),
    FALTA_DE_AR("Falta de ar", "🫁", Grupo.SINTOMA, Medida.INTENSIDADE),
    DOR_NO_PEITO("Dor no peito", "❗", Grupo.SINTOMA, Medida.INTENSIDADE),
    TEXTO("Anotação", "✏️", Grupo.DIA, Medida.NENHUMA);

    /** Sintomas que pedem ajuda na hora, e não um registro no diário. */
    val urgente: Boolean get() = this == FALTA_DE_AR || this == DOR_NO_PEITO
}

val INTENSIDADES = listOf("Bem leve", "Leve", "Média", "Forte", "Muito forte")

data class Nota(val id: String, val tipo: TipoNota, val inicio: Instant, val valor: Int? = null, val texto: String = "") {
    val fim: Instant get() = if (tipo.medida == Medida.MINUTOS) inicio + Duration.ofMinutes((valor ?: 0).toLong()) else inicio

    val resumo: String
        get() = when (tipo.medida) {
            Medida.MINUTOS -> valor?.let { Resumo.tempo(it) }
            Medida.INTENSIDADE -> valor?.let { INTENSIDADES[(it - 1).coerceIn(INTENSIDADES.indices)] }
            Medida.NENHUMA -> null
        }.orEmpty()
}

enum class Refeicao(val nome: String, val emoji: String) {
    CAFE("Café da manhã", "🌅"), ALMOCO("Almoço", "🍽️"), LANCHE("Lanche", "🍎"), JANTAR("Jantar", "🌙");

    companion object {
        fun daHora(h: Int) = when (h) {
            in 4..10 -> CAFE
            in 11..14 -> ALMOCO
            in 15..17 -> LANCHE
            else -> JANTAR
        }
    }
}

/** Valores por 100 g. */
data class Alimento(val id: Int, val nome: String, val categoria: String, val kcal: Double, val proteina: Double, val carbo: Double, val gordura: Double, val fibra: Double) {
    fun porcao(gramas: Int): Nutrientes = (gramas / 100.0).let { Nutrientes(kcal * it, proteina * it, carbo * it, gordura * it, fibra * it) }
}

data class Nutrientes(val kcal: Double = 0.0, val proteina: Double = 0.0, val carbo: Double = 0.0, val gordura: Double = 0.0, val fibra: Double = 0.0) {
    operator fun plus(o: Nutrientes) = Nutrientes(kcal + o.kcal, proteina + o.proteina, carbo + o.carbo, gordura + o.gordura, fibra + o.fibra)
}

data class Comida(val id: String, val nome: String, val categoria: String, val refeicao: Refeicao, val quando: Instant, val gramas: Int, val nutrientes: Nutrientes, val alimento: Int? = null)

data class Agua(val id: String, val quando: Instant, val ml: Int)

fun Instant.dia(fuso: ZoneId = ZoneId.systemDefault()): LocalDate = atZone(fuso).toLocalDate()
