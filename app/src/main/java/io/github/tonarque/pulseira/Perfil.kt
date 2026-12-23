package io.github.tonarque.pulseira

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

enum class Sexo(val nome: String) { FEMININO("Feminino"), MASCULINO("Masculino"), NAO_DIZER("Prefiro não dizer") }

enum class Rotina(val nome: String, val exemplo: String, val fator: Double) {
    PARADA("Quase sempre sentado", "Trabalho sentado, pouca caminhada", 1.2),
    LEVE("Um pouco de movimento", "Caminhadas leves ou treino 1 a 3 vezes por semana", 1.375),
    ATIVA("Ativo", "Treino 3 a 5 vezes por semana ou trabalho em pé", 1.55),
    INTENSA("Muito ativo", "Treino quase todo dia ou trabalho pesado", 1.725),
}

enum class Condicao(val nome: String) {
    PRESSAO("Pressão alta"), DIABETES("Diabetes"), CORACAO("Problema no coração"), ARRITMIA("Arritmia"),
    PULMAO("Asma ou doença no pulmão"), APNEIA("Apneia do sono"), RINS("Doença nos rins"), TIREOIDE("Tireoide"),
    GESTANTE("Gestante ou amamentando"), TRANSTORNO("Transtorno alimentar, atual ou passado"),
}

enum class Objetivo(val nome: String, val apoio: String) {
    COMER_MELHOR("Comer melhor", "Foco na qualidade, sem mexer no peso"),
    MANTER("Manter o peso", "Equilíbrio entre o que entra e o que sai"),
    PERDER("Perder peso aos poucos", "Redução moderada, sem dieta radical"),
    GANHAR("Ganhar massa", "Um pouco mais de energia e proteína"),
}

/** Limites dos avisos. Os padrões só mudam se a pessoa disser que o médico definiu outros. */
data class Limites(val bpmAlto: Int = 120, val bpmBaixo: Int = 40, val oxigenio: Int = 92)

data class Perfil(
    val nascimento: Int? = null,
    val sexo: Sexo = Sexo.NAO_DIZER,
    val altura: Int? = null,
    val peso: Double? = null,
    val rotina: Rotina = Rotina.LEVE,
    val condicoes: Set<Condicao> = emptySet(),
    val remedios: String = "",
    val objetivo: Objetivo = Objetivo.COMER_MELHOR,
    /** Nulo enquanto valem os limites padrão. */
    val limitesDoMedico: Limites? = null,
) {
    val completo: Boolean get() = nascimento != null && altura != null && peso != null
    val limites: Limites get() = limitesDoMedico ?: Limites()

    fun idade(ano: Int): Int? = nascimento?.let { ano - it }

    val imc: Double? get() = if (altura != null && peso != null) peso / ((altura / 100.0) * (altura / 100.0)) else null

    fun json(): JSONObject = JSONObject()
        .putOpt("nascimento", nascimento).put("sexo", sexo.name).putOpt("altura", altura).putOpt("peso", peso)
        .put("rotina", rotina.name).put("condicoes", JSONArray(condicoes.map { it.name })).put("remedios", remedios)
        .put("objetivo", objetivo.name)
        .putOpt("limites", limitesDoMedico?.let { JSONObject().put("alto", it.bpmAlto).put("baixo", it.bpmBaixo).put("oxigenio", it.oxigenio) })

    companion object {
        fun ler(texto: String?): Perfil = runCatching {
            val j = JSONObject(texto ?: return Perfil())
            Perfil(
                nascimento = j.optInt("nascimento").takeIf { it > 0 },
                sexo = Sexo.valueOf(j.getString("sexo")),
                altura = j.optInt("altura").takeIf { it > 0 },
                peso = j.optDouble("peso").takeIf { it > 0 },
                rotina = Rotina.valueOf(j.getString("rotina")),
                condicoes = j.getJSONArray("condicoes").let { l -> List(l.length()) { Condicao.valueOf(l.getString(it)) } }.toSet(),
                remedios = j.optString("remedios"),
                objetivo = Objetivo.valueOf(j.getString("objetivo")),
                limitesDoMedico = j.optJSONObject("limites")?.let { Limites(it.getInt("alto"), it.getInt("baixo"), it.getInt("oxigenio")) },
            )
        }.getOrDefault(Perfil())
    }
}

/** Guarda o perfil só neste celular. */
class GuardaPerfil(contexto: Context) {
    private val dados = contexto.getSharedPreferences("perfil", Context.MODE_PRIVATE)
    fun ler() = Perfil.ler(dados.getString("perfil", null))
    fun gravar(p: Perfil) = dados.edit { putString("perfil", p.json().toString()) }
}
