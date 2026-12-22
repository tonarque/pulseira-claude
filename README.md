# Pulseira Claude

App Android gratuito e de código aberto que lê os dados da sua pulseira no Conexão Saúde (Health Connect). O objetivo é que o Claude possa consultá-los.

**Não é um dispositivo médico e não faz diagnóstico.** Em caso de sintomas, procure um médico. Em emergência, ligue 192 (SAMU).

## Etapas

- [x] **1. Leitura:** mostrar o que a pulseira realmente entrega
- [ ] **2. Servidor pessoal e conector do Claude** ([servidor](servidor/README.md) escrito; falta o app enviar os dados)
- [ ] **3. Perfil, alertas e relatório para o médico**

## O que a etapa 1 faz

- Resume os últimos 14 dias: passos, batimentos, oxigênio e sono
- Mostra, para cada um dos 22 tipos de dados, o primeiro registro, o último e o app de origem
- Compartilha o resumo em texto quando você toca no botão

Ela ainda não tem acesso à internet, não guarda dados e não emite alertas. Dados de ciclo menstrual não são lidos.

## Instalar

Requer Android 10 ou superior com o Conexão Saúde.

1. Na pulseira: sincronize com o Mi Fitness e ligue o Mi Fitness ao Conexão Saúde.
2. No navegador do celular, logado no GitHub (o app do GitHub não mostra o arquivo): abra [Actions](https://github.com/tonarque/pulseira-claude/actions/workflows/apk.yml?query=branch%3Amain), entre na execução mais recente e baixe **pulseira-claude.apk** em **Artifacts**.
3. Abra o arquivo no celular.
4. No app: toque em **Autorizar leitura**.

Cada APK gerado usa uma assinatura de teste diferente. Para atualizar, desinstale a versão anterior. Nada se perde, pois o app não guarda dados.

## Licença

MIT
