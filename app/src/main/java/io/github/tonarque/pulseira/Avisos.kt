package io.github.tonarque.pulseira

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Um aviso e o assunto dele. O assunto evita repetir o mesmo aviso. */
data class Alerta(val assunto: String, val aviso: Aviso)

/** Transforma o que as regras acharam em avisos escritos para a pessoa. */
object Avisos {
    private const val EMERGENCIA = "Com dor no peito, falta de ar, confusão ou desmaio, ligue 192 agora."
    private val UM_DIA = Duration.ofHours(24)

    fun avaliar(
        batimentos: List<Leitura>,
        blocos: List<Bloco>,
        oxigenio: List<Leitura>,
        noites: List<Noite>,
        agora: Instant,
        fuso: ZoneId,
    ): List<Alerta> = buildList {
        val hora = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(fuso)
        fun recente(e: Episodio) = e.fim > agora - UM_DIA
        fun dia(e: Episodio): LocalDate = e.fim.atZone(fuso).toLocalDate()
        fun periodo(e: Episodio) = "entre ${hora.format(e.inicio)} e ${hora.format(e.fim)}"

        Regras.oxigenioBaixo(oxigenio).lastOrNull(::recente)?.let {
            add(Alerta("oxigenio", Aviso(Nivel.HOJE, "Oxigênio em ${it.extremo}%: procure atendimento",
                "${it.medidas} leituras seguidas em 92% ou menos ${periodo(it)}. Ajuste a pulseira, fique parado e meça de novo. Se continuar em 92% ou menos, procure atendimento médico hoje. $EMERGENCIA", it.fim)))
        }
        Regras.batimentoMuitoAlto(batimentos, blocos).lastOrNull(::recente)?.let {
            add(Alerta("muito_alto", Aviso(Nivel.HOJE, "Coração a ${it.medio} bpm parado: procure atendimento",
                "Acima de 120 bpm quase sem passos, ${periodo(it)}. Sente-se, descanse 10 minutos e meça de novo. Se continuar acima de 120, procure atendimento médico hoje. $EMERGENCIA", it.fim)))
        }
        Regras.batimentoMuitoBaixo(batimentos).lastOrNull(::recente)?.let {
            add(Alerta("muito_baixo", Aviso(Nivel.HOJE, "Coração a ${it.medio} bpm: procure um médico",
                "Abaixo de 40 bpm ${periodo(it)}. Meça de novo com a pulseira firme. Se confirmar, fale com um médico hoje, a não ser que ele já tenha dito que isso é normal para você. Com tontura, fraqueza ou desmaio, ligue 192 agora.", it.fim)))
        }

        val altos = Regras.batimentoAlto(batimentos, blocos)
        val diasAltos = altos.map(::dia).distinct()
        if (diasAltos.size >= Regras.DIAS_REPETIDOS) {
            add(Alerta("alto_repetido", Aviso(Nivel.CONSULTA, "Batimentos altos em repouso: marque uma consulta",
                "Em ${diasAltos.size} dos últimos 7 dias, passou de 100 bpm quase sem passos por 20 minutos ou mais. Café, estresse, febre e remédios podem causar isso, mas a repetição merece uma consulta. Leve o relatório do app. $EMERGENCIA", altos.last().fim)))
        } else {
            altos.lastOrNull(::recente)?.let {
                add(Alerta("alto", Aviso(Nivel.ACOMPANHAR, "Batimentos acima de 100 com poucos passos",
                    "Média de ${it.medio} bpm ${periodo(it)}. Café, calor, estresse e esforço sem caminhar são causas comuns. O app avisa se isso se repetir em 3 dias.", it.fim)))
            }
        }
        val diasBaixos = Regras.diasComOxigenioBaixo(oxigenio, fuso)
        if (diasBaixos.size >= Regras.DIAS_REPETIDOS) {
            add(Alerta("oxigenio_repetido", Aviso(Nivel.CONSULTA, "Quedas de oxigênio repetidas: marque uma consulta",
                "Em ${diasBaixos.size} dos últimos 7 dias, houve 3 ou mais leituras em 92% ou menos. Pode ser a posição da pulseira, mas a repetição merece uma consulta. Conte se você ronca ou acorda cansado e leve o relatório do app. $EMERGENCIA",
                oxigenio.last { it.valor <= Regras.OXIGENIO_BAIXO }.quando)))
        }
        Regras.sonoAcelerado(noites)?.let {
            add(Alerta("sono", Aviso(Nivel.ACOMPANHAR, "Batimentos do sono acima do seu normal",
                "Média de ${it.medio} bpm nas últimas 3 noites. Seu normal é perto de ${it.normal}. Infecção, álcool, estresse e noites quentes são causas comuns. Procure um médico se continuar ou se houver sintomas.",
                it.noite.atTime(12, 0).atZone(fuso).toInstant())))
        }
    }

    /** Quanto tempo esperar antes de repetir o mesmo assunto. */
    fun descanso(nivel: Nivel): Duration = when (nivel) {
        Nivel.HOJE -> Duration.ofHours(6)
        Nivel.ACOMPANHAR -> UM_DIA
        Nivel.CONSULTA -> Duration.ofDays(7)
    }
}
