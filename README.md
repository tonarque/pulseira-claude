# Pulseira Claude

App Android gratuito e de código aberto que lê os dados da sua pulseira no Conexão Saúde (Health Connect). O objetivo é que o Claude possa consultá-los.

**Não é um dispositivo médico e não faz diagnóstico.** Em caso de sintomas, procure um médico. Em emergência, ligue 192 (SAMU).

## Etapas

- [x] **1. Leitura:** mostrar o que a pulseira realmente entrega
- [x] **2. [Servidor pessoal](servidor/README.md) e conector do Claude**
- [ ] **3. Avisos** (em teste), **perfil e relatório para o médico**

## O que o app faz hoje

- Resume os últimos 14 dias: passos, batimentos, oxigênio e sono
- Mostra, para cada um dos 22 tipos de dados, o primeiro registro, o último e o app de origem
- Compartilha o resumo em texto quando você toca no botão
- Envia os dados ao **seu** [servidor](servidor/README.md), se você conectar um, mais ou menos de hora em hora
- Apaga os dados do servidor e desconecta quando você quiser

Ele guarda a chave de acesso ao servidor, cifrada pelo Android, e os últimos 10 avisos, se você ligar os avisos.

## Avisos

Rodam no celular, sem internet. As regras estão em [Regras.kt](app/src/main/java/io/github/tonarque/pulseira/Regras.kt) e nenhuma identifica doença:

- **Batimentos acima de 100 com quase nenhum passo:** 3 ou mais medidas em pelo menos 20 minutos, fora de caminhada ou exercício recente
- **Oxigênio em 92% ou menos:** 3 leituras seguidas
- **Batimentos do sono acima do normal da pessoa:** 3 noites seguidas, depois de 14 noites de comparação

Dependem da sincronização da pulseira e podem atrasar horas. **Não servem para emergências.** Os limites foram escolhidos para este projeto e não passaram por validação clínica. Dados de ciclo menstrual não são lidos.

## Instalar

Requer Android 10 ou superior com o Conexão Saúde.

1. Na pulseira: sincronize com o Mi Fitness e ligue o Mi Fitness ao Conexão Saúde.
2. No navegador do celular, logado no GitHub (o app do GitHub não mostra o arquivo): abra [Actions](https://github.com/tonarque/pulseira-claude/actions/workflows/apk.yml?query=branch%3Amain), entre na execução mais recente e baixe **pulseira-claude.apk** em **Artifacts**.
3. Abra o arquivo no celular.
4. No app: toque em **Autorizar leitura**.

Se aparecer erro ao atualizar, desinstale a versão anterior e instale de novo. Os dados no servidor continuam lá; basta conectar de novo com a senha.

### Assinatura do APK

Para o Android aceitar atualizações por cima, crie no GitHub, em **Settings → Secrets and variables → Actions**, o segredo `ASSINATURA` com pelo menos 32 caracteres aleatórios. Guarde-o: a chave é recriada a partir dele. Sem ele, cada APK sai com uma assinatura de teste diferente.

## Licença

MIT
