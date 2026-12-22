import { Falha, json, pagina, escapar, lerJson, lerTexto } from "./http.js";

export const MIN_SENHA = 12;
const RETORNOS = ["https://claude.ai/api/mcp/auth_callback", "https://claude.com/api/mcp/auth_callback"];
const CLIENTE = "claude";
const MIN = 60_000, HORA = 60 * MIN, DIA = 24 * HORA;
const VALIDADE = { codigo: 5 * MIN, acesso: HORA, renovacao: 90 * DIA, aparelho: 365 * DIA };
const JANELA = 15 * MIN, MAX_POR_IP = 5, MAX_GERAL = 50;

const base64url = (bytes) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const sha = async (texto) => new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(texto)));
const resumo = async (texto) => base64url(await sha(texto));

export const senhaValida = (env) => typeof env.SENHA === "string" && env.SENHA.length >= MIN_SENHA;
/** Muda junto com a senha, entao trocar a senha desconecta tudo. */
const versao = (env) => resumo("versao:" + env.SENHA);

export const recurso = (origem) => ({
  resource: `${origem}/mcp`,
  authorization_servers: [origem],
  scopes_supported: ["leitura"],
  bearer_methods_supported: ["header"],
});

export const metadados = (origem) => ({
  issuer: origem,
  authorization_endpoint: `${origem}/authorize`,
  token_endpoint: `${origem}/token`,
  registration_endpoint: `${origem}/register`,
  response_types_supported: ["code"],
  grant_types_supported: ["authorization_code", "refresh_token"],
  code_challenge_methods_supported: ["S256"],
  token_endpoint_auth_methods_supported: ["none"],
  scopes_supported: ["leitura"],
});

/** So o Claude pode se registrar. Nada e gravado, entao ninguem enche o banco por aqui. */
export function registrar(pedido) {
  const uris = pedido?.redirect_uris;
  if (!Array.isArray(uris) || !uris.length || !uris.every((u) => RETORNOS.includes(u))) {
    throw new Falha(400, "invalid_redirect_uri", "Este servidor só aceita o Claude.");
  }
  return json({
    client_id: CLIENTE,
    client_name: "Claude",
    redirect_uris: uris,
    grant_types: ["authorization_code", "refresh_token"],
    response_types: ["code"],
    token_endpoint_auth_method: "none",
  }, 201);
}

const CAMPOS = ["response_type", "client_id", "redirect_uri", "code_challenge", "code_challenge_method", "state", "scope", "resource"];

function conferirPedido(p, origem) {
  const ok = p.get("response_type") === "code" && p.get("client_id") === CLIENTE &&
    RETORNOS.includes(p.get("redirect_uri")) && p.get("code_challenge_method") === "S256" &&
    /^[\w-]{43}$/.test(p.get("code_challenge") ?? "") && (p.get("state") ?? "").length <= 2000 &&
    (!p.get("resource") || p.get("resource").replace(/\/$/, "") === `${origem}/mcp` || p.get("resource").replace(/\/$/, "") === origem);
  if (!ok) throw new Falha(400, "invalid_request", "Pedido de conexão inválido. Comece de novo pelo Claude.");
}

export function formulario(p, origem, env, erro = "", status = 200) {
  conferirPedido(p, origem);
  if (!senhaValida(env)) return pagina("Falta a senha", "<p>Configure o Secret <code>SENHA</code> na Cloudflare e tente de novo.</p>", 503);
  const ocultos = CAMPOS.filter((c) => p.get(c) != null)
    .map((c) => `<input type="hidden" name="${c}" value="${escapar(p.get(c))}">`).join("");
  return pagina("Conectar ao Claude", `<p>O Claude poderá <strong>ler</strong> os dados da sua pulseira guardados neste servidor. Ele não poderá alterar nem apagar.</p>
${erro ? `<p role="alert"><strong>${escapar(erro)}</strong></p>` : ""}
<form method="post" action="/authorize">${ocultos}<label>Senha do servidor<input type="password" name="senha" autocomplete="current-password" required autofocus></label><button>Permitir</button></form>`, status);
}

async function conferirSenha(sql, req, env, senha) {
  if (!senhaValida(env)) throw new Falha(503, "not_configured", "Falta configurar a SENHA na Cloudflare.");
  const agora = Date.now(), ip = req.headers.get("CF-Connecting-IP") ?? "local";
  const a = await sha(String(senha ?? "")), b = await sha(env.SENHA);
  // Daqui ate o registro da tentativa nao ha espera, entao pedidos simultaneos nao furam o limite.
  sql.exec("DELETE FROM tentativas WHERE quando < ?", agora - JANELA);
  const { geral, meu } = sql.exec("SELECT COUNT(*) AS geral, COALESCE(SUM(ip = ?), 0) AS meu FROM tentativas", ip).one();
  if (meu >= MAX_POR_IP || geral >= MAX_GERAL) throw new Falha(429, "too_many_attempts", "Muitas tentativas. Espere 15 minutos.");
  if (crypto.subtle.timingSafeEqual(a, b)) return true;
  sql.exec("INSERT INTO tentativas (ip, quando) VALUES (?, ?)", ip, agora);
  return false;
}

async function emitir(sql, env, tipo, dados = {}) {
  const chave = base64url(crypto.getRandomValues(new Uint8Array(32)));
  const [h, v] = [await resumo(chave), await versao(env)];
  const agora = Date.now();
  sql.exec("DELETE FROM chaves WHERE expira < ?", agora);
  sql.exec("INSERT INTO chaves (resumo, tipo, versao, expira, dados) VALUES (?, ?, ?, ?, ?)", h, tipo, v, agora + VALIDADE[tipo], JSON.stringify(dados));
  return chave;
}

async function procurar(sql, env, tipo, chave) {
  if (!senhaValida(env) || typeof chave !== "string" || !chave) return null;
  const [h, v] = [await resumo(chave), await versao(env)];
  return sql.exec("SELECT * FROM chaves WHERE resumo = ? AND tipo = ? AND versao = ? AND expira > ?", h, tipo, v, Date.now()).toArray()[0] ?? null;
}

export async function entrar(sql, req, origem, env) {
  const p = new URLSearchParams(await lerTexto(req, 20_000));
  conferirPedido(p, origem);
  let certa;
  try {
    certa = await conferirSenha(sql, req, env, p.get("senha"));
  } catch (e) {
    if (e instanceof Falha && e.status === 429) return formulario(p, origem, env, e.message, 429);
    throw e;
  }
  if (!certa) return formulario(p, origem, env, "Senha incorreta.", 401);
  const destino = new URL(p.get("redirect_uri"));
  destino.searchParams.set("code", await emitir(sql, env, "codigo", { desafio: p.get("code_challenge"), retorno: p.get("redirect_uri") }));
  if (p.get("state") != null) destino.searchParams.set("state", p.get("state"));
  return new Response(null, { status: 302, headers: { Location: destino.href, "Cache-Control": "no-store", "Referrer-Policy": "no-referrer" } });
}

export async function trocar(sql, req, env) {
  const p = new URLSearchParams(await lerTexto(req, 20_000));
  const recusar = () => { throw new Falha(400, "invalid_grant", "Autorização inválida ou vencida."); };
  if (p.get("grant_type") === "authorization_code") {
    const desafio = await resumo(p.get("code_verifier") ?? "");
    const linha = await procurar(sql, env, "codigo", p.get("code"));
    // Cada codigo vale uma vez so, mesmo que a troca falhe.
    if (!linha || sql.exec("DELETE FROM chaves WHERE resumo = ? RETURNING 1 AS ok", linha.resumo).toArray().length === 0) recusar();
    const dados = JSON.parse(linha.dados);
    if (dados.desafio !== desafio || dados.retorno !== p.get("redirect_uri")) recusar();
  } else if (p.get("grant_type") === "refresh_token") {
    const linha = await procurar(sql, env, "renovacao", p.get("refresh_token"));
    if (!linha) recusar();
    // A chave antiga vale mais um minuto, para o caso de a resposta se perder no caminho.
    sql.exec("UPDATE chaves SET expira = MIN(expira, ?) WHERE resumo = ?", Date.now() + MIN, linha.resumo);
  } else {
    throw new Falha(400, "unsupported_grant_type", "Tipo de autorização não aceito.");
  }
  return json({
    access_token: await emitir(sql, env, "acesso"),
    token_type: "Bearer",
    expires_in: VALIDADE.acesso / 1000,
    refresh_token: await emitir(sql, env, "renovacao"),
    scope: "leitura",
  });
}

/** O app troca a senha por uma chave propria e nao precisa guardar a senha. */
export async function parear(sql, req, env) {
  const corpo = await lerJson(req, 2_000);
  if (!(await conferirSenha(sql, req, env, corpo?.senha))) throw new Falha(401, "invalid_password", "Senha incorreta.");
  return json({ chave: await emitir(sql, env, "aparelho") });
}

export async function exigir(sql, req, env, tipo, origem) {
  const chave = /^Bearer (.+)$/i.exec(req.headers.get("Authorization") ?? "")?.[1];
  if (await procurar(sql, env, tipo, chave)) return;
  const cabecalhos = origem ? { "WWW-Authenticate": `Bearer resource_metadata="${origem}/.well-known/oauth-protected-resource/mcp", scope="leitura"` } : {};
  throw new Falha(401, "invalid_token", "Conexão ausente ou vencida.", cabecalhos);
}
