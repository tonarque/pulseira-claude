# Pulseira Claude

App Android gratuito e de código aberto que lê os dados da sua pulseira no Conexão Saúde (Health Connect). O objetivo é que o Claude possa consultá-los.

**Não é um dispositivo médico e não faz diagnóstico.** Em caso de sintomas, procure um médico. Em emergência, ligue 192 (SAMU).

## Etapas

- [x] **1. Leitura:** mostrar o que a pulseira realmente entrega
- [x] **2. [Servidor pessoal](servidor/README.md) e conector do Claude**
- [x] **3. Avisos, gráficos e relatório em PDF para o médico**
- [x] **4. Perfil, diário, comida com plano em etapas e widgets**

## O que o app faz hoje

- Mostra passos, batimentos, oxigênio e sono do dia, com gráficos animados de dia, semana e mês
- Guarda um diário de atividades e sintomas, com atalhos de um toque
- Calcula o que você comeu, com 591 alimentos da tabela TACO, e propõe um plano em etapas
- Avisa quando a pulseira passa 6 horas sem enviar dados
- Tem 2 widgets para a tela inicial
- Compara 7 ou 30 dias com o período anterior e cria um PDF para levar ao médico
- Avisa, no celular e na pulseira, quando algo pede um médico
- Envia os dados ao **seu** [servidor](servidor/README.md), se você conectar um, mais ou menos de hora em hora
- Apaga os dados do servidor e desconecta quando você quiser

Ele guarda a chave de acesso ao servidor, cifrada pelo Android, e os últimos 20 avisos, se você ligar os avisos.

## Avisos

Rodam no celular, sem internet. As regras estão em [Regras.kt](app/src/main/java/io/github/tonarque/pulseira/Regras.kt) e nenhuma identifica doença:

**Procure atendimento hoje**

- Oxigênio em 92% ou menos em 3 leituras seguidas ([limite usado pelo NHS](https://www.england.nhs.uk/coronavirus/documents/covid-19-standard-operating-procedure-covid-oximetry-home/))
- Batimentos acima de 120 bpm por 10 minutos ou mais com quase nenhum passo, ou abaixo de 40 bpm por 10 minutos ou mais ([padrão de aviso do Apple Watch](https://www.apple.com/sg/healthcare/apple-watch/))

**Marque uma consulta**

- Batimentos acima de 100 bpm com quase nenhum passo, por 20 minutos ou mais, em 3 dos últimos 7 dias
- 3 ou mais leituras de oxigênio em 92% ou menos em 3 dos últimos 7 dias

**Só para acompanhar, sem notificação:** um episódio isolado acima de 100 bpm e batimentos do sono acima do normal da pessoa por 3 noites.

Dependem da sincronização da pulseira e podem atrasar horas. **Não servem para emergências.** A combinação das regras é uma escolha deste projeto e não passou por validação clínica. Dados de ciclo menstrual não são lidos.

## Instalar

Requer Android 10 ou superior com o Conexão Saúde.

1. Na pulseira: sincronize com o Mi Fitness e ligue o Mi Fitness ao Conexão Saúde.
2. No navegador do celular, logado no GitHub (o app do GitHub não mostra o arquivo): abra [Actions](https://github.com/tonarque/pulseira-claude/actions/workflows/apk.yml?query=branch%3Amain), entre na execução mais recente e baixe **pulseira-claude.apk** em **Artifacts**.
3. Abra o arquivo no celular.
4. No app: toque em **Autorizar leitura**.
5. Para receber avisos na pulseira: ligue os avisos no app, envie um teste e, no Mi Fitness, escolha Pulseira Claude em **Dispositivo → Notificações e chamadas → Notificações de aplicativos**.

Se aparecer erro ao atualizar, desinstale a versão anterior e instale de novo. Os dados no servidor continuam lá; basta conectar de novo com a senha.

### Assinatura do APK

Para o Android aceitar atualizações por cima, crie no GitHub, em **Settings → Secrets and variables → Actions**, o segredo `ASSINATURA` com pelo menos 32 caracteres aleatórios. Guarde-o: a chave é recriada a partir dele. Sem ele, cada APK sai com uma assinatura de teste diferente.

## Comida e plano

As metas são estimativas para adultos saudáveis: gasto de repouso por Mifflin-St Jeor vezes o nível de atividade, com redução de no máximo 500 kcal por dia e nunca abaixo do gasto de repouso. O app **não dá meta** para menores de 18 anos, gestantes, pessoas com diabetes, doença nos rins, baixo peso ou transtorno alimentar, e não propõe perda de peso depois dos 65 anos. Não substitui nutricionista.

Alimentos: [Tabela TACO](https://nepa.unicamp.br/publicacoes/tabela-taco-excel/), 4ª edição, NEPA/Unicamp, na versão JSON de [marcelosanto/tabela_taco](https://github.com/marcelosanto/tabela_taco) (licença MIT). Dois tipos de leite sem calorias na TACO usam valores aproximados do USDA.

## Licença

MIT
