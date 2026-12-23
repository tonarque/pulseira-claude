// Sobe o servidor de verdade (workerd) com um banco vazio e percorre login, envio e consulta.
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { createHash, randomBytes } from "node:crypto";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const porta = 8799, B = `http://127.0.0.1:${porta}`, senha = "senha-somente-de-teste";
const pasta = mkdtempSync(join(tmpdir(), "pulseira-"));
let saida = "", proc;

async function subir(...vars) {
  proc = spawn("npx", ["wrangler", "dev", "--port", porta, "--ip", "127.0.0.1", "--persist-to", pasta, ...vars], { detached: true, env: { ...process.env, WRANGLER_SEND_METRICS: "false" } });
  proc.stdout.on("data", (d) => (saida += d)); proc.stderr.on("data", (d) => (saida += d));
  for (let i = 0; i < 120; i++) {
    try { if ((await fetch(B)).ok) return; } catch {}
    await new Promise((r) => setTimeout(r, 500));
  }
  throw new Error("O servidor não subiu:\n" + saida);
}
async function parar() {
  const fim = new Promise((r) => proc.once("exit", r));
  try { process.kill(-proc.pid, "SIGTERM"); } catch { return; }
  await fim; await new Promise((r) => setTimeout(r, 500));
}

const enviar = (rota, corpo, chave, metodo = "POST") => fetch(B + rota, { method: metodo, headers: { "Content-Type": "application/json", ...(chave && { Authorization: `Bearer ${chave}` }) }, body: corpo === undefined ? undefined : JSON.stringify(corpo) });
const form = (rota, dados) => fetch(B + rota, { method: "POST", redirect: "manual", body: new URLSearchParams(dados) });
const retorno = "https://claude.ai/api/mcp/auth_callback";
const verificador = randomBytes(32).toString("base64url");
const pedido = { response_type: "code", client_id: "claude", redirect_uri: retorno, code_challenge: createHash("sha256").update(verificador).digest("base64url"), code_challenge_method: "S256", state: "a\"><b", resource: `${B}/mcp` };
let n = 0;
const ok = (nome) => console.log(`ok ${++n} - ${nome}`);

try {
  await subir();
  assert.match(await (await fetch(B)).text(), /falta a senha/);
  assert.equal((await enviar("/api/parear", { senha: "" })).status, 503);
  assert.equal((await form("/authorize", { ...pedido, senha: "undefined" })).status, 503);
  ok("sem senha configurada, nada abre");
  await parar(); await subir("--var", `SENHA:${senha}`);

  const semChave = await enviar("/mcp", {});
  assert.equal(semChave.status, 401);
  assert.match(semChave.headers.get("www-authenticate"), /oauth-protected-resource\/mcp/);
  assert.equal((await (await fetch(B + "/.well-known/oauth-protected-resource/mcp")).json()).resource, `${B}/mcp`);
  assert.equal((await enviar("/api/dados", {})).status, 401);
  assert.equal((await enviar("/api/dados", undefined, "x", "DELETE")).status, 401);
  ok("sem login, recusa e aponta onde entrar");

  assert.equal((await enviar("/register", { redirect_uris: ["https://exemplo.com/x"] })).status, 400);
  assert.equal((await enviar("/register", { redirect_uris: [retorno] })).status, 201);
  assert.equal((await fetch(`${B}/authorize?` + new URLSearchParams({ ...pedido, redirect_uri: "https://exemplo.com" }), { redirect: "manual" })).status, 400);
  assert.equal((await fetch(`${B}/authorize?` + new URLSearchParams({ ...pedido, code_challenge_method: "plain" }))).status, 400);
  const tela = await (await fetch(`${B}/authorize?` + new URLSearchParams(pedido))).text();
  assert.ok(tela.includes("a&quot;&gt;&lt;b") && !tela.includes('a"><b'));
  ok("só aceita o retorno do Claude, exige PKCE e escapa a tela");

  const entrar = async () => {
    const r = await form("/authorize", { ...pedido, senha });
    assert.equal(r.status, 302);
    const u = new URL(r.headers.get("location"));
    assert.equal(u.origin + u.pathname, retorno); assert.equal(u.searchParams.get("state"), pedido.state);
    return u.searchParams.get("code");
  };
  const troca = (code, code_verifier = verificador) => form("/token", { grant_type: "authorization_code", client_id: "claude", redirect_uri: retorno, code, code_verifier });
  assert.equal((await troca(await entrar(), "errado")).status, 400);
  const codigo = await entrar();
  const chaves = await (await troca(codigo)).json();
  assert.ok(chaves.access_token && chaves.refresh_token);
  assert.equal((await troca(codigo)).status, 400);
  const novas = await (await form("/token", { grant_type: "refresh_token", refresh_token: chaves.refresh_token })).json();
  assert.ok(novas.access_token);
  assert.equal((await form("/token", { grant_type: "refresh_token", refresh_token: novas.access_token })).status, 400);
  ok("login completo, código de uso único e renovação");

  const { chave } = await (await enviar("/api/parear", { senha })).json();
  assert.equal((await enviar("/mcp", {}, chave)).status, 401);
  assert.equal((await enviar("/api/dados", {}, novas.access_token)).status, 401);
  ok("chave do app não lê e chave do Claude não grava");

  const t = Date.parse("2026-12-22T02:30:00Z"); // 21/12 às 23:30 em São Paulo
  const r = (registro, tipo, origem, ...amostras) => ({ registro, tipo, origem, desvio: -180, amostras });
  const lote = {
    registros: [r("b1", "batimentos", "pulseira", [t, t, 60], [t + 60000, t + 60000, 70], [t + 3600000, t + 3600000, 80]), r("p1", "passos", "pulseira", [t, t + 1000, 100]), r("p2", "passos", "celular", [t, t + 1000, 90]), r("s1", "sono", "pulseira", [t, t + 1, 337])],
    dias: [{ data: "2026-12-21", passos: 100, bpm_min: 60, bpm_medio: 65, bpm_max: 70 }],
  };
  assert.deepEqual(await (await enviar("/api/dados", lote, chave)).json(), { registros: 4, amostras: 6, dias: 1, apagados: 0 });
  await enviar("/api/dados", lote, chave);
  await enviar("/api/dados", { registros: [r("s1", "sono", "pulseira", [t, t + 1, 485])] }, chave);
  assert.equal((await enviar("/api/dados", { registros: [r("z", "batimentos", "x", [t, t, 1]), r("z", "inventado", "x")] }, chave)).status, 400);
  assert.equal((await enviar("/api/dados", { x: "a".repeat(1_100_000) }, chave)).status, 413);
  ok("grava, substitui registro atualizado e recusa lote inválido inteiro");

  const mcp = async (method, params, id = 1) => (await enviar("/mcp", { jsonrpc: "2.0", id, method, params }, novas.access_token)).json();
  const chamar = async (name, args) => { const x = (await mcp("tools/call", { name, arguments: args })).result; return x.isError ? x : JSON.parse(x.content[0].text); };
  assert.equal((await mcp("initialize", { protocolVersion: "2025-06-18" })).result.protocolVersion, "2025-06-18");
  assert.equal((await enviar("/mcp", { jsonrpc: "2.0", method: "notifications/initialized" }, novas.access_token)).status, 202);
  assert.equal((await mcp("tools/list")).result.tools.length, 5);
  assert.equal((await mcp("nada")).error.code, -32601);
  ok("fala o protocolo do Claude");

  const s = await chamar("situacao_dados");
  assert.equal(s.tipos.find((x) => x.tipo === "batimentos").amostras, 3);
  assert.equal(s.tipos.find((x) => x.tipo === "batimentos").primeira, "2026-12-21T23:30:00-03:00");
  assert.deepEqual((await chamar("resumo_diario", { de: "2026-12-20", ate: "2026-12-22" })).dias, [{ data: "2026-12-21", passos: 100, bpm_min: 60, bpm_medio: 65, bpm_max: 70, oxigenio_min: null, oxigenio_medio: null, sono_minutos: null }]);
  const horas = await chamar("consultar_medidas", { tipo: "batimentos", de: "2026-12-21", ate: "2026-12-22" });
  assert.deepEqual(horas.grupos.map((g) => [g.periodo, g.minimo, g.media, g.maximo]), [["2026-12-21T23:00", 60, 65, 70], ["2026-12-22T00:00", 80, 80, 80]]);
  assert.deepEqual((await chamar("consultar_medidas", { tipo: "passos", de: "2026-12-21", ate: "2026-12-21", agrupar: "dia" })).grupos.map((g) => [g.origem, g.total]), [["celular", 90], ["pulseira", 100]]);
  assert.deepEqual((await chamar("consultar_medidas", { tipo: "sono", de: "2026-12-21", ate: "2026-12-21", agrupar: "nenhum" })).medidas.map((m) => m.valor), [485]);
  assert.ok((await chamar("consultar_medidas", { tipo: "sono", de: "2026-02-30", ate: "2026-12-21" })).isError);
  ok("consulta no fuso certo, sem misturar origens");

  const c = { perfil: { peso: 80 }, notas: [{ quando: t, tipo: "Treino", valor: "45 min", texto: "" }], comidas: [150, 76.5].map((kcal, i) => ({ quando: t + i, refeicao: "Jantar", nome: "Arroz", gramas: 100, kcal, proteina: 2.5, carbo: 28, gordura: 0.2, fibra: 1.6 })), aguas: [{ quando: t, ml: 200 }] };
  assert.equal((await enviar("/api/caderno", c, novas.access_token)).status, 401);
  assert.deepEqual(await chamar("perfil_saude"), { perfil: null });
  assert.deepEqual(await (await enviar("/api/caderno", c, chave)).json(), { notas: 1, comidas: 2, aguas: 1 });
  assert.equal((await enviar("/api/caderno", { ...c, aguas: [{ quando: t, ml: "x" }] }, chave)).status, 400);
  assert.deepEqual((await chamar("perfil_saude")).perfil, { peso: 80 });
  const d = await chamar("diario_e_comida", { de: "2026-12-21", ate: "2026-12-21" });
  assert.equal(d.diario[0].quando, "2026-12-21T23:30");
  assert.deepEqual(d.totais_por_dia, { "2026-12-21": { kcal: 226.5, proteina: 5, carbo: 56, gordura: 0.4, fibra: 3.2, agua_ml: 200 } });
  assert.equal((await chamar("diario_e_comida", { de: "2026-12-22", ate: "2026-12-22" })).refeicoes.length, 0);
  assert.equal((await enviar("/api/caderno", undefined, chave, "DELETE")).status, 200);
  assert.deepEqual(await chamar("perfil_saude"), { perfil: null });
  await enviar("/api/caderno", c, chave);
  ok("perfil, diário e comida: grava, consulta, recusa inválido e apaga");

  await enviar("/api/dados", { apagados: ["b1"] }, chave);
  assert.ok(!(await chamar("situacao_dados")).tipos.some((x) => x.tipo === "batimentos"));
  assert.equal((await enviar("/api/dados", undefined, chave, "DELETE")).status, 200);
  assert.deepEqual(await chamar("situacao_dados"), { ultima_sincronizacao: null, tipos: [] });
  assert.deepEqual(await chamar("perfil_saude"), { perfil: null });
  ok("apaga um registro e apaga tudo");

  const tentativas = await Promise.all(Array.from({ length: 12 }, () => enviar("/api/parear", { senha: "errada" })));
  assert.equal(tentativas.filter((x) => x.status === 401).length, 5);
  assert.equal((await enviar("/api/parear", { senha })).status, 429);
  ok("bloqueia após 5 senhas erradas, mesmo simultâneas");

  await parar(); await subir("--var", "SENHA:outra-senha-de-teste");
  assert.equal((await enviar("/mcp", {}, novas.access_token)).status, 401);
  assert.equal((await enviar("/api/dados", {}, chave)).status, 401);
  ok("trocar a senha desconecta tudo");
  console.log("Tudo certo.");
} catch (e) {
  console.error(e, "\n--- servidor\n", saida.slice(-3000));
  process.exitCode = 1;
} finally {
  await parar(); rmSync(pasta, { recursive: true, force: true });
}
