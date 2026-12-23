package io.github.tonarque.pulseira

import android.content.Context
import java.text.Normalizer

/** Tabela TACO (NEPA/Unicamp, 4ª edição), que vai dentro do app. A busca não usa internet. */
class Alimentos(linhas: Sequence<String>) {
    private class Item(val alimento: Alimento, val busca: String)

    private val itens = linhas.filter { it.isNotBlank() }.map { l ->
        val c = l.split('\t')
        Item(Alimento(c[0].toInt(), c[1], c[2], c[3].toDouble(), c[4].toDouble(), c[5].toDouble(), c[6].toDouble(), c[7].toDouble()), simples(c[1]))
    }.toList()

    val quantos: Int get() = itens.size

    fun por(id: Int): Alimento? = itens.firstOrNull { it.alimento.id == id }?.alimento

    /** Ignora acentos e a ordem das palavras. Quem começa com o texto vem primeiro. */
    fun buscar(texto: String, limite: Int = 40): List<Alimento> {
        val palavras = simples(texto).split(' ', ',').filter { it.isNotBlank() }
        if (palavras.isEmpty()) return emptyList()
        return itens.filter { i -> palavras.all { it in i.busca } }
            .sortedWith(compareBy({ !it.busca.startsWith(palavras[0]) }, { "cru" in it.busca && "cru" !in palavras }, { it.busca.length }))
            .take(limite).map { it.alimento }
    }

    companion object {
        private val ACENTOS = Regex("\\p{Mn}+")
        fun simples(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(ACENTOS, "")
        fun abrir(contexto: Context) = contexto.assets.open("alimentos.tsv").bufferedReader().useLines { Alimentos(it) }
    }
}
