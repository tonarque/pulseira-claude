import { Falha } from "./http.js";

/**
 * Perfil, diario, comidas e agua, so quando a pessoa liga o envio no app.
 * Chega sempre a lista inteira dos ultimos 60 dias, guardada em blocos por dia de envio unico:
 * cada envio troca o anterior, entao o que foi apagado no celular some daqui tambem.
 */
const LISTAS = {
  notas: { max: 3000, campos: { quando: "data", tipo: "texto", valor: "texto", texto: "texto" } },
  comidas: { max: 3000, campos: { quando: "data", refeicao: "texto", nome: "texto", gramas: "numero", kcal: "numero", proteina: "numero", carbo: "numero", gordura: "numero", fibra: "numero" } },
  aguas: { max: 3000, campos: { quando: "data", ml: "numero" } },
};
const POR_BLOCO = 500;

export const criar = (sql) => sql.exec("CREATE TABLE IF NOT EXISTS caderno (nome TEXT NOT NULL, parte INTEGER NOT NULL, dados TEXT NOT NULL, PRIMARY KEY (nome, parte)) WITHOUT ROWID");
export const apagar = (sql) => sql.exec("DELETE FROM caderno");

const invalido = (m) => { throw new Falha(400, "invalid_data", m); };
const VALIDAR = {
  data: (v) => Number.isSafeInteger(v) && v >= 0 && v <= 8.64e15,
  numero: (v) => Number.isFinite(v),
  texto: (v) => typeof v === "string" && v.length <= 500,
};

export function gravar(sql, corpo) {
  const perfil = corpo?.perfil;
  if (!perfil || typeof perfil !== "object" || Array.isArray(perfil) || JSON.stringify(perfil).length > 5000) invalido("Perfil inválido.");
  apagar(sql);
  const por = (nome, parte, dados) => sql.exec("INSERT INTO caderno VALUES (?, ?, ?)", nome, parte, JSON.stringify(dados));
  por("perfil", 0, perfil);
  const total = {};
  for (const [nome, { max, campos }] of Object.entries(LISTAS)) {
    const lista = corpo[nome] ?? [];
    if (!Array.isArray(lista) || lista.length > max) invalido(`Lista inválida: ${nome}.`);
    // Guarda so os campos conhecidos.
    const limpa = lista.map((i) => Object.fromEntries(Object.entries(campos).map(([c, tipo]) => VALIDAR[tipo](i?.[c]) ? [c, i[c]] : invalido(`Item inválido em ${nome}.`))));
    for (let i = 0; i < limpa.length; i += POR_BLOCO) por(nome, i / POR_BLOCO, limpa.slice(i, i + POR_BLOCO));
    total[nome] = lista.length;
  }
  return total;
}

const ler = (sql, nome) => sql.exec("SELECT dados FROM caderno WHERE nome = ? ORDER BY parte", nome).toArray().map((l) => JSON.parse(l.dados));

export const perfil = (sql) => ler(sql, "perfil")[0] ?? null;

/** As datas usam o fuso das medidas da pulseira, que vem do celular da pessoa. */
export function periodo(sql, de, ate) {
  const desvio = sql.exec("SELECT desvio FROM medidas ORDER BY inicio DESC LIMIT 1").toArray()[0]?.desvio ?? -180;
  const local = (ms) => new Date(ms + desvio * 60_000).toISOString().slice(0, 16);
  const pegar = (nome) => ler(sql, nome).flat().map((i) => ({ ...i, quando: local(i.quando) }))
    .filter((i) => i.quando.slice(0, 10) >= de && i.quando.slice(0, 10) <= ate).sort((a, b) => a.quando.localeCompare(b.quando));
  const notas = pegar("notas"), comidas = pegar("comidas"), aguas = pegar("aguas");
  const dias = {};
  const dia = (q) => (dias[q.slice(0, 10)] ??= { kcal: 0, proteina: 0, carbo: 0, gordura: 0, fibra: 0, agua_ml: 0 });
  for (const c of comidas) for (const k of ["kcal", "proteina", "carbo", "gordura", "fibra"]) dia(c.quando)[k] = Math.round((dia(c.quando)[k] + c[k]) * 10) / 10;
  for (const a of aguas) dia(a.quando).agua_ml += a.ml;
  return { diario: notas, refeicoes: comidas, totais_por_dia: dias };
}
