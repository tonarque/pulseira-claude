import { DurableObject } from "cloudflare:workers";
import * as banco from "./banco.js";
import * as caderno from "./caderno.js";
import * as acesso from "./acesso.js";
import { mcp } from "./mcp.js";
import { json, pagina, lerJson, Falha } from "./http.js";

const MAX_CORPO = 1_000_000;

/** Um unico cofre guarda os dados do dono do servidor. */
export class Cofre extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.sql = ctx.storage.sql;
    banco.criar(this.sql);
    caderno.criar(this.sql);
  }

  async fetch(req) {
    try {
      return await this.rotear(req);
    } catch (e) {
      if (e instanceof Falha) return json({ error: e.codigo, error_description: e.message }, e.status, e.cabecalhos);
      console.error("erro interno:", e?.message);
      return json({ error: "server_error" }, 500);
    }
  }

  async rotear(req) {
    const url = new URL(req.url);
    const rota = `${req.method} ${url.pathname}`;
    const { sql, env } = this;

    if (rota === "GET /") return inicio(url, env);
    if (req.method === "GET" && url.pathname.startsWith("/.well-known/oauth-protected-resource")) return json(acesso.recurso(url.origin));
    if (req.method === "GET" && url.pathname.startsWith("/.well-known/oauth-authorization-server")) return json(acesso.metadados(url.origin));
    if (rota === "POST /register") return acesso.registrar(await lerJson(req, 20_000));
    if (rota === "GET /authorize") return acesso.formulario(url.searchParams, url.origin, env);
    if (rota === "POST /authorize") return acesso.entrar(sql, req, url.origin, env);
    if (rota === "POST /token") return acesso.trocar(sql, req, env);

    if (url.pathname === "/mcp") {
      await acesso.exigir(sql, req, env, "acesso", url.origin);
      if (req.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
      return mcp(sql, await lerJson(req, 100_000));
    }

    if (rota === "POST /api/parear") return acesso.parear(sql, req, env);
    if (url.pathname === "/api/dados") {
      await acesso.exigir(sql, req, env, "aparelho");
      if (req.method === "POST") {
        const corpo = await lerJson(req, MAX_CORPO);
        return json(this.ctx.storage.transactionSync(() => banco.gravar(sql, corpo)));
      }
      if (req.method === "DELETE") {
        this.ctx.storage.transactionSync(() => {
          banco.apagarTudo(sql);
          caderno.apagar(sql);
        });
        return json({ apagado: true });
      }
    }
    if (url.pathname === "/api/caderno") {
      await acesso.exigir(sql, req, env, "aparelho");
      if (req.method === "POST") {
        const corpo = await lerJson(req, MAX_CORPO);
        return json(this.ctx.storage.transactionSync(() => caderno.gravar(sql, corpo)));
      }
      if (req.method === "DELETE") {
        this.ctx.storage.transactionSync(() => caderno.apagar(sql));
        return json({ apagado: true });
      }
    }
    return json({ error: "not_found" }, 404);
  }
}

function inicio(url, env) {
  const pronto = acesso.senhaValida(env);
  return pagina("Pulseira Claude", pronto
    ? `<p>O servidor está no ar.</p><p>Endereço do conector para o Claude:</p><p><code>${url.origin}/mcp</code></p>`
    : `<p>O servidor está no ar, mas <strong>falta a senha</strong>.</p>
       <p>Na Cloudflare, abra este Worker e vá em Settings → Variables and Secrets. Adicione um item do tipo <strong>Secret</strong> chamado <code>SENHA</code>, com pelo menos ${acesso.MIN_SENHA} caracteres.</p>`);
}

export default {
  fetch(req, env) {
    return env.COFRE.get(env.COFRE.idFromName("principal")).fetch(req);
  },
};
