package io.github.tonarque.pulseira.tela

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import io.github.tonarque.pulseira.Agua
import io.github.tonarque.pulseira.Alimento
import io.github.tonarque.pulseira.Comida
import io.github.tonarque.pulseira.DiaDetalhado
import io.github.tonarque.pulseira.Estado
import io.github.tonarque.pulseira.Metrica
import io.github.tonarque.pulseira.Nota
import io.github.tonarque.pulseira.Perfil
import io.github.tonarque.pulseira.R
import java.time.LocalDate

/** O que as telas podem pedir. Os valores padrão servem para os testes. */
class Acoes(
    val atualizar: () -> Unit = {},
    val autorizar: () -> Unit = {},
    val detalhes: suspend (LocalDate) -> DiaDetalhado? = { null },
    val mudarMeta: (Int) -> Unit = {},
    val ligarAvisos: () -> Unit = {},
    val desligarAvisos: () -> Unit = {},
    val testarAviso: () -> Unit = {},
    val conectar: (String, String) -> Unit = { _, _ -> },
    val enviar: () -> Unit = {},
    val desconectar: (Boolean) -> Unit = {},
    val relatorio: (Int) -> Unit = {},
    val privacidade: () -> Unit = {},
    val salvarPerfil: (Perfil) -> Unit = {},
    val anotar: (Nota) -> Unit = {},
    val apagarNota: (String) -> Unit = {},
    val comer: (Comida) -> Unit = {},
    val apagarComida: (String) -> Unit = {},
    val beber: (Agua) -> Unit = {},
    val apagarAgua: (String) -> Unit = {},
    val buscarAlimento: suspend (String) -> List<Alimento> = { emptyList() },
    val alimentos: suspend (List<Int>) -> List<Alimento> = { emptyList() },
    val enviarCaderno: (Boolean) -> Unit = {},
    val ligar192: () -> Unit = {},
)

enum class Aba(val nome: String, val icone: Int) {
    HOJE("Hoje", R.drawable.ic_hoje),
    DIARIO("Diário", R.drawable.ic_diario),
    COMIDA("Comida", R.drawable.ic_comida),
    RELATORIOS("Relatórios", R.drawable.ic_relatorio),
    AVISOS("Avisos", R.drawable.ic_sino),
}

/** Telas que abrem por cima das abas. */
enum class Extra { AJUSTES, PERFIL }

@Composable
fun App(estado: Estado, acoes: Acoes, semNotificacao: Boolean = false, abaInicial: Aba = Aba.HOJE, metricaInicial: Metrica? = null, extraInicial: Extra? = null) {
    var aba by rememberSaveable { mutableStateOf(abaInicial) }
    var metrica by rememberSaveable { mutableStateOf(metricaInicial) }
    var extra by rememberSaveable { mutableStateOf(extraInicial) }
    BackHandler(extra != null || metrica != null || aba != Aba.HOJE) {
        when {
            extra != null -> extra = null
            metrica != null -> metrica = null
            else -> aba = Aba.HOJE
        }
    }
    Scaffold(
        Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                Aba.entries.forEach { a ->
                    NavigationBarItem(
                        selected = aba == a,
                        onClick = {
                            aba = a
                            metrica = null
                            extra = null
                        },
                        icon = { Icon(painterResource(a.icone), null) },
                        label = { Text(a.nome) },
                    )
                }
            }
        },
    ) { margens ->
        AnimatedContent(
            Triple(aba, metrica, extra),
            Modifier.padding(margens).fillMaxSize(),
            transitionSpec = { (fadeIn() + slideInVertically { it / 24 }) togetherWith fadeOut() },
            label = "tela",
        ) { (a, m, e) ->
            if (e == Extra.PERFIL) TelaPerfil(estado.perfil, estado.hoje.year, sair = { extra = null }, salvar = {
                acoes.salvarPerfil(it)
                extra = null
            })
            else if (e == Extra.AJUSTES) TelaAjustes(estado, acoes, voltar = { extra = null }, verPerfil = { extra = Extra.PERFIL })
            else if (m != null) TelaMetrica(m, estado, acoes) { metrica = null }
            else when (a) {
                Aba.HOJE -> TelaHoje(estado, acoes, abrir = { metrica = it }, verAvisos = { aba = Aba.AVISOS }, verAjustes = { extra = Extra.AJUSTES }, verPerfil = { extra = Extra.PERFIL })
                Aba.DIARIO -> TelaDiario(estado, acoes)
                Aba.COMIDA -> TelaComida(estado, acoes, abrirPerfil = { extra = Extra.PERFIL })
                Aba.RELATORIOS -> TelaRelatorios(estado, acoes)
                Aba.AVISOS -> TelaAvisos(estado, acoes, semNotificacao)
            }
        }
    }
}
