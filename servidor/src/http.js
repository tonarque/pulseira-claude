export class Falha extends Error {
  constructor(status, codigo, mensagem, cabecalhos = {}) {
    super(mensagem);
    Object.assign(this, { status, codigo, cabecalhos });
  }
}

const COMUNS = {
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
  "Referrer-Policy": "no-referrer",
  "Strict-Transport-Security": "max-age=31536000",
};

export const json = (dados, status = 200, extra = {}) =>
  new Response(JSON.stringify(dados), { status, headers: { "Content-Type": "application/json", ...COMUNS, ...extra } });

export const escapar = (s) =>
  String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);

export const pagina = (titulo, corpo, status = 200) =>
  new Response(`<!DOCTYPE html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${escapar(titulo)}</title>
<style>:root{color-scheme:light dark}body{font:17px/1.5 system-ui,sans-serif;max-width:30rem;margin:3rem auto;padding:0 1.25rem}input,button{font:inherit;width:100%;box-sizing:border-box;padding:.75rem;margin:.4rem 0}code{overflow-wrap:anywhere}</style></head><body><h1>${escapar(titulo)}</h1>${corpo}</body></html>`, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "X-Frame-Options": "DENY",
      "Content-Security-Policy": "default-src 'none'; style-src 'unsafe-inline'; form-action 'self' https://claude.ai https://claude.com; frame-ancestors 'none'; base-uri 'none'",
      ...COMUNS,
    },
  });

/** Le o corpo parando no limite, mesmo sem Content-Length. */
export async function lerTexto(req, limite) {
  if (!req.body) return "";
  const partes = [];
  let total = 0;
  for await (const parte of req.body) {
    total += parte.byteLength;
    if (total > limite) throw new Falha(413, "too_large", "Envio grande demais.");
    partes.push(parte);
  }
  return new Blob(partes).text();
}

export async function lerJson(req, limite) {
  const texto = await lerTexto(req, limite);
  try {
    return JSON.parse(texto);
  } catch {
    throw new Falha(400, "invalid_request", "O corpo precisa ser JSON válido.");
  }
}
