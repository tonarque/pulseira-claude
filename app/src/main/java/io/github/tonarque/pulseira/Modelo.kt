package io.github.tonarque.pulseira

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

enum class TipoEtapa(val nome: String) { ACORDADO("Acordado"), REM("REM"), LEVE("Leve"), PROFUNDO("Profundo") }

data class Etapa(val inicio: Instant, val fim: Instant, val tipo: TipoEtapa) {
    val minutos: Long get() = Duration.between(inicio, fim).toMinutes()
}

data class Sono(val inicio: Instant, val fim: Instant, val etapas: List<Etapa> = emptyList())

/** Tudo o que os gráficos de um dia precisam. */
data class DiaDetalhado(
    val data: LocalDate,
    val batimentos: List<Leitura> = emptyList(),
    val oxigenio: List<Leitura> = emptyList(),
    val passosPorHora: List<Long?> = List(24) { null },
    val sono: Sono? = null,
) {
    /** Hora da medida mais recente feita pela pulseira. */
    val ultimaMedida: Instant? get() = listOfNotNull(batimentos.lastOrNull()?.quando, oxigenio.lastOrNull()?.quando).maxOrNull()
}

enum class Nivel(val medico: Boolean) { HOJE(true), CONSULTA(true), ACOMPANHAR(false), PULSEIRA(false) }

data class Aviso(val nivel: Nivel, val titulo: String, val texto: String, val quando: Instant)

data class EstadoServidor(
    val endereco: String? = null,
    val conectado: Boolean = false,
    val ultimoEnvio: Long = 0,
    val erro: String? = null,
    val andamento: String? = null,
)

data class EstadoAvisos(
    val ligado: Boolean = false,
    val verificado: Long = 0,
    val noites: Int = 0,
    val lista: List<Aviso> = emptyList(),
)

data class Estado(
    val hoje: LocalDate = LocalDate.now(),
    val disponivel: Boolean = true,
    val carregando: Boolean = true,
    val autorizado: Boolean = true,
    val segundoPlano: Boolean = true,
    val erro: String? = null,
    /** Do mais antigo para o mais novo, um por dia, sem falhas. */
    val dias: List<Dia> = emptyList(),
    val diaDeHoje: DiaDetalhado? = null,
    val meta: Int = 7000,
    val servidor: EstadoServidor = EstadoServidor(),
    val avisos: EstadoAvisos = EstadoAvisos(),
    val perfil: Perfil = Perfil(),
    /** Do mais novo para o mais antigo, dos últimos 60 dias. */
    val notas: List<Nota> = emptyList(),
    val comidas: List<Comida> = emptyList(),
    val aguas: List<Agua> = emptyList(),
    val enviarCaderno: Boolean = false,
)
