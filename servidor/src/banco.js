import { Falha } from "./http.js";

export const TIPOS = {
  passos: "passos", distancia: "m", andares: "andares", elevacao: "m", calorias_ativas: "kcal", calorias_totais: "kcal",
  exercicio: "min", velocidade: "km/h", batimentos: "bpm", batimento_repouso: "bpm", variabilidade_cardiaca: "ms",
  oxigenio: "%", respiracao: "por minuto", temperatura: "°C", sono: "min", peso: "kg", altura: "cm", gordura: "%",
  vo2_maximo: "ml/min/kg", pressao_sistolica: "mmHg", pressao_diastolica: "mmHg", glicose: "mg/dL", metabolismo_basal: "kcal/dia",
};
export const SOMAVEIS = new Set(["passos", "distancia", "andares", "elevacao", "calorias_ativas", "calorias_totais", "exercicio", "sono"]);
export const COLUNAS_DIA = ["passos", "bpm_min", "bpm_medio", "bpm_max", "oxigenio_min", "oxigenio_medio", "sono_minutos"];
const MAX_ITENS = 2000, MAX_LINHAS = 500, HORA = 3_600_000;

export function criar(sql) {
  sql.exec(`
    CREATE TABLE IF NOT EXISTS medidas (
      id TEXT PRIMARY KEY, registro TEXT NOT NULL, tipo TEXT NOT NULL, inicio INTEGER NOT NULL, fim INTEGER NOT NULL,
      desvio INTEGER NOT NULL, valor REAL NOT NULL, origem TEXT NOT NULL) WITHOUT ROWID;
    CREATE INDEX IF NOT EXISTS medidas_tipo ON medidas (tipo, inicio);
    CREATE INDEX IF NOT EXISTS medidas_registro ON medidas (registro);
    CREATE TABLE IF NOT EXISTS dias (data TEXT PRIMARY KEY, ${COLUNAS_DIA.map((c) => c + " REAL").join(", ")}) WITHOUT ROWID;
    CREATE TABLE IF NOT EXISTS estado (nome TEXT PRIMARY KEY, valor INTEGER NOT NULL) WITHOUT ROWID;
    CREATE TABLE IF NOT EXISTS chaves (resumo TEXT PRIMARY KEY, tipo TEXT NOT NULL, versao TEXT NOT NULL, expira INTEGER NOT NULL, dados TEXT NOT NULL) WITHOUT ROWID;
    CREATE TABLE IF NOT EXISTS tentativas (ip TEXT NOT NULL, quando INTEGER NOT NULL);
  `);
}

const invalido = (m) => { throw new Falha(400, "invalid_data", m); };
const texto = (v, max) => typeof v === "string" && v.length > 0 && v.length <= max;
const inteiro = (v) => Number.isSafeInteger(v);
export const dataValida = (d) => typeof d === "string" && /^\d{4}-\d\d-\d\d$/.test(d) && !Number.isNaN(Date.parse(d)) && new Date(d).toISOString().startsWith(d);

function lista(corpo, nome) {
  const l = corpo?.[nome] ?? [];
  if (!Array.isArray(l) || l.length > MAX_ITENS) invalido(`"${nome}" precisa ser uma lista de até ${MAX_ITENS} itens.`);
  return l;
}

/**
 * registros: [{ registro, tipo, desvio (minutos do fuso), origem, amostras: [[inicio, fim, valor], ...] }]
 * dias: [{ data, passos, bpm_min, ... }], ja sem contar em dobro celular e pulseira
 * apagados: [registro]
 * Reenviar um registro substitui o anterior inteiro.
 */
export function gravar(sql, corpo) {
  const registros = lista(corpo, "registros"), dias = lista(corpo, "dias"), apagados = lista(corpo, "apagados");
  let amostras = 0;
  for (const r of apagados) {
    if (!texto(r, 200)) invalido("Identificador inválido em apagados.");
    sql.exec("DELETE FROM medidas WHERE registro = ?", r);
  }
  for (const r of registros) {
    if (!texto(r?.registro, 200) || !Object.hasOwn(TIPOS, r.tipo) || !texto(r.origem, 200) || !inteiro(r.desvio) || Math.abs(r.desvio) > 1080 || !Array.isArray(r.amostras)) invalido("Registro inválido.");
    if ((amostras += r.amostras.length) > MAX_ITENS) invalido(`Envie até ${MAX_ITENS} amostras por vez.`);
    // Um registro pode ter mais de um tipo (pressao), por isso o tipo entra na troca e no id.
    sql.exec("DELETE FROM medidas WHERE registro = ? AND tipo = ?", r.registro, r.tipo);
    for (const a of r.amostras) {
      if (!Array.isArray(a) || !inteiro(a[0]) || !inteiro(a[1]) || a[0] < 0 || a[1] < a[0] || a[1] > 8.64e15 || !Number.isFinite(a[2])) invalido("Amostra inválida.");
      sql.exec("INSERT OR REPLACE INTO medidas VALUES (?, ?, ?, ?, ?, ?, ?, ?)", `${r.registro}|${r.tipo}|${a[0]}`, r.registro, r.tipo, a[0], a[1], r.desvio, a[2], r.origem);
    }
  }
  for (const d of dias) {
    if (!dataValida(d?.data)) invalido("Data inválida em dias.");
    const valores = COLUNAS_DIA.map((c) => d[c] ?? null);
    if (!valores.every((v) => v === null || Number.isFinite(v))) invalido("Valor inválido em dias.");
    sql.exec(`INSERT OR REPLACE INTO dias VALUES (?${", ?".repeat(COLUNAS_DIA.length)})`, d.data, ...valores);
  }
  sql.exec("INSERT OR REPLACE INTO estado VALUES ('sincronizado', ?)", Date.now());
  return { registros: registros.length, amostras, dias: dias.length, apagados: apagados.length };
}

/** Apaga as medidas. Mantem as conexoes, para o app continuar pareado. */
export function apagarTudo(sql) {
  sql.exec("DELETE FROM medidas");
  sql.exec("DELETE FROM dias");
  sql.exec("DELETE FROM estado");
}

const local = (ms, desvio) => {
  const s = Math.abs(desvio), sinal = desvio < 0 ? "-" : "+", dois = (n) => String(n).padStart(2, "0");
  return new Date(ms + desvio * 60_000).toISOString().slice(0, 19) + sinal + dois(Math.floor(s / 60)) + ":" + dois(s % 60);
};

export function situacao(sql) {
  const quando = sql.exec("SELECT valor FROM estado WHERE nome = 'sincronizado'").toArray()[0]?.valor;
  const tipos = sql.exec("SELECT tipo, COUNT(*) AS amostras, MIN(inicio) AS a, MAX(inicio) AS b, desvio FROM medidas GROUP BY tipo ORDER BY tipo").toArray();
  return {
    ultima_sincronizacao: quando ? new Date(quando).toISOString() : null,
    tipos: tipos.map((t) => ({ tipo: t.tipo, unidade: TIPOS[t.tipo], amostras: t.amostras, primeira: local(t.a, t.desvio), ultima: local(t.b, t.desvio) })),
  };
}

export const diario = (sql, de, ate) => sql.exec("SELECT * FROM dias WHERE data BETWEEN ? AND ? ORDER BY data LIMIT 366", de, ate).toArray();

/** As datas sao do fuso em que a medida foi feita. */
export function medidas(sql, { tipo, de, ate, agrupar }) {
  const a = Date.parse(de), b = Date.parse(ate) + 24 * HORA;
  // A faixa mais larga usa o indice. O filtro exato aplica o fuso de cada medida.
  const filtro = "tipo = ? AND inicio >= ? AND inicio < ? AND inicio + desvio * 60000 >= ? AND inicio + desvio * 60000 < ?";
  const params = [tipo, a - 18 * HORA, b + 18 * HORA, a, b];
  if (agrupar === "nenhum") {
    const linhas = sql.exec(`SELECT inicio, fim, desvio, valor, origem FROM medidas WHERE ${filtro} ORDER BY inicio LIMIT ${MAX_LINHAS + 1}`, ...params).toArray();
    return {
      cortado: linhas.length > MAX_LINHAS,
      medidas: linhas.slice(0, MAX_LINHAS).map((l) => ({ inicio: local(l.inicio, l.desvio), ...(l.fim > l.inicio && { fim: local(l.fim, l.desvio) }), valor: l.valor, origem: l.origem })),
    };
  }
  const passo = agrupar === "hora" ? HORA : 24 * HORA;
  // Por origem, para nunca somar celular e pulseira como se fossem coisas diferentes.
  const linhas = sql.exec(`SELECT (inicio + desvio * 60000) / ${passo} AS g, origem, COUNT(*) AS n, MIN(valor) AS menor, AVG(valor) AS media, MAX(valor) AS maior, SUM(valor) AS soma
    FROM medidas WHERE ${filtro} GROUP BY g, origem ORDER BY g, origem LIMIT ${MAX_LINHAS + 1}`, ...params).toArray();
  const r1 = (n) => Math.round(n * 10) / 10;
  return {
    cortado: linhas.length > MAX_LINHAS,
    grupos: linhas.slice(0, MAX_LINHAS).map((l) => ({
      periodo: new Date(l.g * passo).toISOString().slice(0, agrupar === "hora" ? 16 : 10), origem: l.origem, amostras: l.n,
      ...(SOMAVEIS.has(tipo) ? { total: r1(l.soma) } : { minimo: r1(l.menor), media: r1(l.media), maximo: r1(l.maior) }),
    })),
  };
}
