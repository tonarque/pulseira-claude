package io.github.tonarque.pulseira

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/** Diário, comidas e água. Fica só no celular, a menos que a pessoa ligue o envio ao servidor dela. */
class Caderno(contexto: Context) : SQLiteOpenHelper(contexto.applicationContext, "caderno.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notas (id TEXT PRIMARY KEY, tipo TEXT NOT NULL, inicio INTEGER NOT NULL, valor INTEGER, texto TEXT NOT NULL)")
        db.execSQL("CREATE TABLE comidas (id TEXT PRIMARY KEY, nome TEXT NOT NULL, categoria TEXT NOT NULL, refeicao TEXT NOT NULL, quando INTEGER NOT NULL, gramas INTEGER NOT NULL, kcal REAL NOT NULL, proteina REAL NOT NULL, carbo REAL NOT NULL, gordura REAL NOT NULL, fibra REAL NOT NULL, alimento INTEGER)")
        db.execSQL("CREATE TABLE aguas (id TEXT PRIMARY KEY, quando INTEGER NOT NULL, ml INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX notas_inicio ON notas (inicio)")
        db.execSQL("CREATE INDEX comidas_quando ON comidas (quando)")
        db.execSQL("CREATE INDEX aguas_quando ON aguas (quando)")
    }

    override fun onUpgrade(db: SQLiteDatabase, antiga: Int, nova: Int) = Unit

    fun gravar(n: Nota) = por("notas", ContentValues().apply {
        put("id", n.id); put("tipo", n.tipo.name); put("inicio", n.inicio.toEpochMilli()); put("valor", n.valor); put("texto", n.texto)
    })

    fun gravar(c: Comida) = por("comidas", ContentValues().apply {
        put("id", c.id); put("nome", c.nome); put("categoria", c.categoria); put("refeicao", c.refeicao.name)
        put("quando", c.quando.toEpochMilli()); put("gramas", c.gramas); put("kcal", c.nutrientes.kcal)
        put("proteina", c.nutrientes.proteina); put("carbo", c.nutrientes.carbo); put("gordura", c.nutrientes.gordura)
        put("fibra", c.nutrientes.fibra); put("alimento", c.alimento)
    })

    fun gravar(a: Agua) = por("aguas", ContentValues().apply { put("id", a.id); put("quando", a.quando.toEpochMilli()); put("ml", a.ml) })

    private fun por(tabela: String, v: ContentValues) {
        writableDatabase.insertWithOnConflict(tabela, null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun apagarNota(id: String) = apagar("notas", id)
    fun apagarComida(id: String) = apagar("comidas", id)
    fun apagarAgua(id: String) = apagar("aguas", id)

    private fun apagar(tabela: String, id: String) {
        writableDatabase.delete(tabela, "id = ?", arrayOf(id))
    }

    fun notas(desde: Instant): List<Nota> = ler("notas", "inicio", desde) {
        Nota(it.getString(0), TipoNota.valueOf(it.getString(1)), Instant.ofEpochMilli(it.getLong(2)), if (it.isNull(3)) null else it.getInt(3), it.getString(4))
    }

    fun comidas(desde: Instant): List<Comida> = ler("comidas", "quando", desde) {
        Comida(
            it.getString(0), it.getString(1), it.getString(2), Refeicao.valueOf(it.getString(3)), Instant.ofEpochMilli(it.getLong(4)), it.getInt(5),
            Nutrientes(it.getDouble(6), it.getDouble(7), it.getDouble(8), it.getDouble(9), it.getDouble(10)), if (it.isNull(11)) null else it.getInt(11),
        )
    }

    fun aguas(desde: Instant): List<Agua> = ler("aguas", "quando", desde) { Agua(it.getString(0), Instant.ofEpochMilli(it.getLong(1)), it.getInt(2)) }

    private fun <T> ler(tabela: String, coluna: String, desde: Instant, item: (Cursor) -> T): List<T> =
        readableDatabase.query(tabela, null, "$coluna >= ?", arrayOf(desde.toEpochMilli().toString()), null, null, "$coluna DESC").use { c ->
            buildList { while (c.moveToNext()) add(item(c)) }
        }

    companion object {
        /** O que vai ao servidor, se a pessoa ligar. */
        fun json(perfil: Perfil, notas: List<Nota>, comidas: List<Comida>, aguas: List<Agua>): String = JSONObject()
            .put("perfil", perfil.json())
            .put("notas", JSONArray(notas.map { JSONObject().put("quando", it.inicio.toEpochMilli()).put("tipo", it.tipo.nome).put("valor", it.resumo).put("texto", it.texto) }))
            .put("comidas", JSONArray(comidas.map {
                JSONObject().put("quando", it.quando.toEpochMilli()).put("refeicao", it.refeicao.nome).put("nome", it.nome).put("gramas", it.gramas)
                    .put("kcal", Math.round(it.nutrientes.kcal)).put("proteina", umaCasa(it.nutrientes.proteina)).put("carbo", umaCasa(it.nutrientes.carbo))
                    .put("gordura", umaCasa(it.nutrientes.gordura)).put("fibra", umaCasa(it.nutrientes.fibra))
            }))
            .put("aguas", JSONArray(aguas.map { JSONObject().put("quando", it.quando.toEpochMilli()).put("ml", it.ml) }))
            .toString()

        private fun umaCasa(v: Double) = Math.round(v * 10) / 10.0
    }
}
