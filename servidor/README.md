# Servidor pessoal

Guarda os dados da sua pulseira na **sua** conta da Cloudflare e os entrega ao seu Claude, somente para leitura. Cada pessoa publica o próprio servidor.

## Publicar

1. Na Cloudflare: **Workers & Pages → Create → Import a repository** e escolha este repositório (ou a sua cópia).
2. Preencha:
   - **Project name:** `pulseira-claude`
   - **Build command:** vazio
   - **Deploy command:** `npx wrangler deploy`
   - **Path** (em Advanced settings; pode aparecer como Root directory): `servidor`
3. Depois de publicado: **Settings → Variables and Secrets → Add**, tipo **Secret**, nome `SENHA`, com pelo menos 12 caracteres. Use uma senha longa e só deste servidor.
4. Abra o endereço `https://pulseira-claude.SEU-NOME.workers.dev`. Ele mostra o endereço do conector.
5. No Claude: adicione um conector personalizado com esse endereço (termina em `/mcp`) e entre com a senha.

Trocar a `SENHA` desconecta o Claude e o app.

## Segurança

- Login OAuth com PKCE, aceitando só o retorno do Claude
- Bloqueio por 15 minutos após 5 senhas erradas
- O Claude só lê; o app só grava e apaga
- No banco ficam só resumos (SHA-256) das chaves de acesso; registro de acessos desligado
- Os dados de saúde ficam no banco da sua conta. Quem tem acesso à sua conta da Cloudflare pode vê-los, então ative a verificação em duas etapas

## Desenvolver

    npm ci
    npm test
