package io.github.tonarque.pulseira

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Meta do dia. Sem números quando o caso pede um profissional; o motivo explica. */
data class MetaNutricional(val kcal: Int? = null, val proteina: Int? = null, val aviso: String? = null, val esconderCalorias: Boolean = false)

data class DiaNutricional(val data: LocalDate, val total: Nutrientes = Nutrientes(), val refeicoes: Int = 0, val frutasVerduras: Int = 0, val aguaMl: Int = 0, val temFeijao: Boolean = false)

data class Passo(val titulo: String, val texto: String, val dica: String, val cumpriu: (DiaNutricional) -> Boolean)

data class Andamento(val passo: Passo, val numero: Int, val dias: List<Boolean>, val concluido: Boolean, val atual: Boolean) {
    val feitos: Int get() = dias.count { it }
}

/**
 * Contas de alimentação. São estimativas para adultos saudáveis e não substituem nutricionista.
 * Gasto de repouso: equação de Mifflin-St Jeor. Redução: até 500 kcal por dia, nunca abaixo do gasto de repouso.
 */
object Nutricao {
    const val DIAS_PARA_AVANCAR = 5
    private const val FRUTAS_VERDURAS = 400
    private const val FIBRAS = 25.0
    private const val VERDURAS = "Verduras, hortaliças e derivados"
    private const val FRUTAS = "Frutas e derivados"
    private const val LEGUMINOSAS = "Leguminosas e derivados"

    fun repouso(p: Perfil, ano: Int): Double? {
        val idade = p.idade(ano) ?: return null
        val base = 10 * (p.peso ?: return null) + 6.25 * (p.altura ?: return null) - 5 * idade
        return base + when (p.sexo) {
            Sexo.MASCULINO -> 5.0
            Sexo.FEMININO -> -161.0
            Sexo.NAO_DIZER -> -78.0
        }
    }

    fun meta(p: Perfil, ano: Int): MetaNutricional {
        if (Condicao.TRANSTORNO in p.condicoes) return MetaNutricional(
            aviso = "Aqui o app não mostra calorias nem metas. Você pode anotar o que quiser, sem contas. Um nutricionista e um psicólogo podem cuidar disso com você.", esconderCalorias = true,
        )
        val repouso = repouso(p, ano) ?: return MetaNutricional(aviso = "Complete seu perfil para ver uma estimativa.")
        val idade = p.idade(ano) ?: 0
        val imc = p.imc ?: 0.0
        val motivo = when {
            idade < 18 -> "Antes dos 18 anos, a quantidade certa muda com o crescimento. Fale com um pediatra ou nutricionista."
            Condicao.GESTANTE in p.condicoes -> "Na gestação e na amamentação, as necessidades mudam. Combine a quantidade com quem acompanha você."
            Condicao.RINS in p.condicoes -> "Com doença nos rins, proteína e água precisam de limite individual. Combine com seu médico ou nutricionista."
            Condicao.DIABETES in p.condicoes -> "Com diabetes, mudar a alimentação pode exigir ajuste de remédio. Combine a meta com seu médico ou nutricionista."
            imc < 18.5 -> "Seu peso está abaixo da faixa comum para a altura. Um médico ou nutricionista pode orientar melhor que uma conta."
            else -> null
        }
        if (motivo != null) return MetaNutricional(aviso = motivo)
        val gasto = repouso * p.rotina.fator
        val peso = p.peso ?: 0.0
        val piso = max(repouso, if (p.sexo == Sexo.FEMININO) 1200.0 else 1500.0)
        return when (p.objetivo) {
            Objetivo.PERDER ->
                if (imc < 25) MetaNutricional(redondo(gasto), (peso * 0.8).roundToInt(), "Seu peso já está na faixa comum para a altura, então a meta é de manutenção. Para perder peso, converse antes com um nutricionista.")
                else if (idade >= 65) MetaNutricional(redondo(gasto), (peso * 1.0).roundToInt(), "Depois dos 65 anos, perder peso sem acompanhamento pode levar músculo junto. A meta é de manutenção; combine a perda com um médico ou nutricionista.")
                else MetaNutricional(redondo(min(gasto, max(piso, gasto - min(500.0, gasto * 0.2)))), (peso * 1.0).roundToInt())
            Objetivo.GANHAR -> MetaNutricional(redondo(gasto + 250), (peso * 1.4).roundToInt())
            else -> MetaNutricional(redondo(gasto), (peso * 0.8).roundToInt())
        }
    }

    private fun redondo(v: Double) = (v / 50).roundToInt() * 50

    fun dia(data: LocalDate, comidas: List<Comida>, aguas: List<Agua>): DiaNutricional {
        val doDia = comidas.filter { it.quando.dia() == data }
        return DiaNutricional(
            data = data,
            total = doDia.fold(Nutrientes()) { s, c -> s + c.nutrientes },
            refeicoes = doDia.map { it.refeicao }.distinct().size,
            frutasVerduras = doDia.filter { it.categoria == VERDURAS || it.categoria == FRUTAS }.sumOf { it.gramas },
            aguaMl = aguas.filter { it.quando.dia() == data }.sumOf { it.ml },
            temFeijao = doDia.any { it.categoria == LEGUMINOSAS },
        )
    }

    fun passos(meta: MetaNutricional): List<Passo> = buildList {
        if (meta.esconderCalorias) return@buildList
        add(Passo("Conhecer seu prato", "Anote pelo menos 3 refeições no dia.", "Não precisa mudar nada ainda. Anotar já mostra onde vale mexer.") { it.refeicoes >= 3 })
        add(Passo("Mais frutas e verduras", "Chegue a $FRUTAS_VERDURAS g no dia, a recomendação da OMS.", "Uma fruta no café, salada no almoço e no jantar já chegam perto.") { it.frutasVerduras >= FRUTAS_VERDURAS })
        add(Passo("Feijão e fibras", "Coma feijão, lentilha ou grão-de-bico, ou chegue a ${FIBRAS.toInt()} g de fibras.", "Arroz com feijão é um ótimo começo.") { it.temFeijao || it.total.fibra >= FIBRAS })
        meta.proteina?.let { alvo -> add(Passo("Proteína ao longo do dia", "Chegue a $alvo g de proteína.", "Divida entre as refeições: ovo, feijão, carne, peixe, leite ou iogurte.") { it.total.proteina >= alvo }) }
    }

    /**
     * Uma etapa termina quando é cumprida em 5 de 7 dias seguidos, em qualquer momento.
     * Uma semana ruim depois não desfaz o que já foi feito.
     */
    fun plano(meta: MetaNutricional, dias: List<DiaNutricional>): List<Andamento> {
        var aberta = true
        return passos(meta).mapIndexed { i, p ->
            val cumpridos = dias.sortedBy { it.data }.map(p.cumpriu)
            val pronto = cumpridos.windowed(7, partialWindows = true).any { s -> s.count { it } >= DIAS_PARA_AVANCAR }
            val atual = aberta && !pronto
            if (atual) aberta = false
            Andamento(p, i + 1, cumpridos.takeLast(7), pronto, atual)
        }
    }
}
