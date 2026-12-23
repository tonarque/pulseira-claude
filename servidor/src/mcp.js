import * as banco from "./banco.js";
import * as caderno from "./caderno.js";
import { json } from "./http.js";

const VERSOES = ["2025-11-25", "2025-06-18", "2025-03-26"];
const INSTRUCOES = `Dados de saúde da pulseira do próprio usuário, lidos do Conexão Saúde. Somente leitura.
Comece por situacao_dados para saber o que existe e quando foi a última sincronização. Valor nulo ou ausente significa sem dado, não zero.
Perfil, diário e comida só existem se a pessoa ligou o envio no app, e a comida pode estar incompleta. Se o perfil citar transtorno alimentar, não comente calorias, peso nem metas.
Para passos ou sono por dia use resumo_diario, que não conta em dobro celular e pulseira nem registros de sono repetidos.
São medidas de pulseira, sujeitas a erro, e não servem para diagnóstico. Compare com o padrão da própria pessoa, trate leituras isoladas com cautela e recomende um médico quando algo persistir ou houver sintomas.`;

const data = (d) => ({ type: "string", pattern: "^\\d{4}-\\d{2}-\\d{2}$", description: d });
const periodo = { de: data("Primeiro dia, AAAA-MM-DD"), ate: data("Último dia, incluído, AAAA-MM-DD") };
const leitura = { readOnlyHint: true, destructiveHint: false, idempotentHint: true, openWorldHint: false };

const FERRAMENTAS = [
  { name: "situacao_dados", title: "Situação dos dados", description: "Lista os tipos de dados guardados, com quantidade, primeira e última medida, e a hora da última sincronização.", inputSchema: { type: "object", properties: {}, additionalProperties: false }, annotations: leitura },
  { name: "resumo_diario", title: "Resumo diário", description: "Passos, batimentos (mín, média, máx), oxigênio (mín, média) e minutos de sono de cada dia. O sono conta no dia em que a pessoa acordou. Até 366 dias.", inputSchema: { type: "object", properties: periodo, required: ["de", "ate"], additionalProperties: false }, annotations: leitura },
  { name: "consultar_medidas", title: "Consultar medidas", description: "Medidas de um tipo em um período, uma a uma ou agrupadas por hora ou dia e por app de origem. Devolve até 500 linhas; se vier cortado, reduza o período ou agrupe. Origens diferentes podem medir a mesma coisa, então não some.", inputSchema: { type: "object", properties: { tipo: { type: "string", enum: Object.keys(banco.TIPOS) }, ...periodo, agrupar: { type: "string", enum: ["nenhum", "hora", "dia"], default: "hora" } }, required: ["tipo", "de", "ate"], additionalProperties: false }, annotations: leitura },
  { name: "perfil_saude", title: "Perfil de saúde", description: "Ano de nascimento, altura, peso, condições, remédios e objetivo informados pela própria pessoa. Vazio se ela não ligou o envio.", inputSchema: { type: "object", properties: {}, additionalProperties: false }, annotations: leitura },
  { name: "diario_e_comida", title: "Diário e comida", description: "Atividades, sintomas, café, remédios e anotações, além de refeições e água com totais por dia. Até 60 dias. Ajuda a explicar mudanças nos batimentos e no sono.", inputSchema: { type: "object", properties: periodo, required: ["de", "ate"], additionalProperties: false }, annotations: leitura },
];

function executar(sql, nome, args) {
  if (nome === "situacao_dados") return banco.situacao(sql);
  if (nome === "perfil_saude") return { perfil: caderno.perfil(sql) };
  if (!banco.dataValida(args.de) || !banco.dataValida(args.ate) || args.de > args.ate) throw new Error("Use datas AAAA-MM-DD, com \"de\" antes ou igual a \"ate\".");
  if (nome === "diario_e_comida") return caderno.periodo(sql, args.de, args.ate);
  if (nome === "resumo_diario") return { dias: banco.diario(sql, args.de, args.ate) };
  const agrupar = args.agrupar ?? "hora";
  if (!Object.hasOwn(banco.TIPOS, args.tipo) || !["nenhum", "hora", "dia"].includes(agrupar)) throw new Error("Tipo ou agrupamento desconhecido.");
  return { tipo: args.tipo, unidade: banco.TIPOS[args.tipo], ...banco.medidas(sql, { ...args, agrupar }) };
}

export function mcp(sql, m) {
  const erro = (code, message, status = 200) => json({ jsonrpc: "2.0", id: m?.id ?? null, error: { code, message } }, status);
  if (!m || Array.isArray(m) || m.jsonrpc !== "2.0") return erro(-32600, "Pedido inválido.", 400);
  if (m.id === undefined || typeof m.method !== "string") return new Response(null, { status: 202 });
  const certo = (result) => json({ jsonrpc: "2.0", id: m.id, result });

  switch (m.method) {
    case "initialize":
      return certo({
        protocolVersion: VERSOES.includes(m.params?.protocolVersion) ? m.params.protocolVersion : VERSOES[0],
        capabilities: { tools: {} },
        serverInfo: { name: "pulseira-claude", title: "Pulseira", version: "0.2.0" },
        instructions: INSTRUCOES,
      });
    case "ping": return certo({});
    case "tools/list": return certo({ tools: FERRAMENTAS });
    case "tools/call": {
      const { name, arguments: args } = m.params ?? {};
      if (!FERRAMENTAS.some((f) => f.name === name)) return erro(-32602, "Ferramenta desconhecida.");
      try {
        return certo({ content: [{ type: "text", text: JSON.stringify(executar(sql, name, args ?? {})) }] });
      } catch (e) {
        return certo({ isError: true, content: [{ type: "text", text: e.message }] });
      }
    }
    default: return erro(-32601, "Método desconhecido.");
  }
}
