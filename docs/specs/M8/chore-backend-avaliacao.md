# Spec — `chore/backend-avaliacao`

| | |
|---|---|
| Fase | M8 · Prioridade P0 · Tamanho M |
| Depende de | `feat/contas/schema-remoto`, `feat/contas/cliente-supabase`, `feat/contas/sincronizacao`; família só se for entregue |
| Épico | Contas e sincronização / Entrega para avaliadores |
| Issues | M8.17 (#122), M8.18 (#123), M8.19 (#124) |
| Adequado para | Só com a pessoa no loop. Criar o projeto Supabase, configurar Auth/SMTP, guardar a chave de serviço e decidir orçamento são da pessoa; scripts, SQL, monitoramento e testes são do ZCode. |

## 1. Resultado esperado

Durante a janela de avaliação, o APK consegue criar conta, entrar, sincronizar e testar família
(se a feature estiver entregue), com um backend dedicado que não pausa, não expõe dados de
terceiros e tem dados fictícios prontos para o avaliador.

## 2. Contexto

A seção 2.2 do roadmap escolheu o Supabase para contas, dados, fotos e tempo real. O plano
gratuito pausa projetos após 7 dias de inatividade (M4.6 prevê um ping semanal), o provedor de
e-mail embutido limita o envio e o app é offline-first. Uma avaliação aberta não pode depender de
o avaliador "tentar de novo amanhã" nem de o projeto estar acordado por sorte.

Se M4/M6 forem cortados do escopo final, este branch não inventa conta: a avaliação acontece em
modo visitante, o guia registra a limitação e o backend fica fora da release. O spec só se
aplica ao que foi entregue.

**Leia antes de começar**

1. `docs/ROADMAP.md`, seção 2.2 (backend) e seção 2.5 (entrega).
2. `docs/specs/M4/` e `docs/specs/M6/`, quando existirem: schema, RLS e contratos já decididos.
3. `docs/AVALIACAO.md`: contas, dados fictícios e limitações que o avaliador vê.
4. `docs/RELEASE.md`: o backend precisa estar compatível com o APK publicado.
5. Código de contas/sync que estiver na `main`; não crie uma segunda fonte de verdade.

**Estado atual:** não há projeto Supabase nem pasta `supabase/` na `main`; as features de conta
e família ainda não foram implementadas. Este branch depende delas.

## 3. Decisões já tomadas

- Projeto Supabase dedicado à avaliação, separado de qualquer projeto pessoal ou de produção.
- RLS é obrigatório; nenhuma tabela fica pública sem política.
- A chave `service_role` nunca entra no APK, no repositório ou em log.
- Dados de demonstração são fictícios e recriáveis por script.
- O app continua offline-first; a indisponibilidade do backend não pode apagar dados locais.
- A janela de avaliação e o orçamento do Gemini/Supabase são definidos pela pessoa; o spec exige
  que existam e que o monitoramento cubra essa janela.

## 4. Tarefas

### M8.17 — Projeto, Auth, RLS e migrations

- **O que:** preparar o projeto Supabase de avaliação com o schema já definido em M4, RLS testado
  e credenciais configuradas.
- **Arquivos:** criar `supabase/config.toml`, migrations em `supabase/migrations/`, testes em
  `supabase/tests/`; atualizar `README.md` e `docs/RELEASE.md` com o ambiente de avaliação.
- **Como, a pessoa:**
  1. Crie um projeto Supabase separado, na região mais próxima dos avaliadores.
  2. Configure o Auth: e-mail/senha habilitado, provedor Google se estiver no escopo, URL de
     retorno do app e política de senha.
  3. Decida e registre o caminho de e-mail: SMTP próprio ou confirmação desativada durante a
     janela. A opção escolhida precisa permitir que um avaliador crie a conta sem depender do
     limite de 2 e-mails por hora.
  4. Guarde `SUPABASE_URL` e `SUPABASE_ANON_KEY` para o app; `SUPABASE_SERVICE_ROLE_KEY` só no
     servidor/CI.
- **Como, o ZCode:**
  1. Traga o schema e as policies de M4/M6 para `supabase/migrations/`; não duplique tabelas.
  2. Adicione testes pgTAP de RLS para dois usuários: cada um só lê e escreve as próprias linhas;
     membros de família só veem o que a política permite.
  3. Configure o cliente do app para apontar ao projeto de avaliação por `BuildConfig`/variante,
     sem hardcoded de chave de serviço.
  4. Valide o fluxo de cadastro, login, logout e sincronização em aparelho real.
  5. Documente no README como recriar o ambiente e como aplicar migrations.
- **Critérios de aceitação:**
  - [ ] `supabase db push` aplica as migrations em um projeto limpo.
  - [ ] `supabase test db` passa, incluindo o isolamento entre dois usuários.
  - [ ] Cadastro/login/logout funcionam no APK de release em aparelho real.
  - [ ] Nenhuma tabela está sem RLS; a chave de serviço não aparece no APK nem no repositório.
  - [ ] O app aponta para o projeto de avaliação, não para um projeto pessoal.
- **Verificação:** `supabase test db`, `./gradlew :app:testDebugUnitTest`, cadastro em aparelho,
  consulta ao banco com dois usuários e `grep` por chave de serviço.
- **Não fazer:** usar dados reais, desativar RLS para a demo, colocar a chave de serviço no app
  ou reaproveitar o projeto de produção.
- **Ponto de verificação:** rode os testes de RLS e o build antes de seguir.

### M8.18 — Dados fictícios e contas de demonstração

- **O que:** criar um seed recriável com despesas, categorias e uma família de demonstração, sem
  dados pessoais.
- **Arquivos:** criar `supabase/seed.sql` ou `supabase/demo/` com scripts e README; atualizar
  `docs/AVALIACAO.md` com as contas e os valores esperados.
- **Como:**
  1. Defina duas contas fictícias (A e B) com e-mails de demonstração e senhas publicáveis, sem
     dados de pessoas reais.
  2. Crie despesas com valores em centavos, datas fixas e categorias que cubram os casos do
     roteiro: uma despesa manual, uma escaneada, uma com categoria personalizada e uma com foto
     fictícia.
  3. Crie uma família com A como dono e B como membro, um convite pendente e uma despesa
     compartilhada com cota de cada um, se a feature estiver entregue.
  4. Escreva um script de reset que apaga os dados de demonstração e recria o seed sem tocar em
     outros usuários.
  5. Registre as credenciais nas notas da release e no guia; não use e-mail pessoal.
- **Critérios de aceitação:**
  - [ ] O seed roda em um projeto limpo e é idempotente ou tem reset seguro.
  - [ ] As duas contas entram no app e veem os dados esperados.
  - [ ] A família de demonstração permite testar os dois lados sem criar dados novos.
  - [ ] Nenhum dado pessoal, recibo real ou e-mail de terceiro está no seed.
  - [ ] O reset não apaga contas de avaliadores fora do escopo.
- **Verificação:** rodar o seed em um projeto de teste, entrar com A e B no app, conferir a
  família e o reset; `grep` por e-mails pessoais.
- **Não fazer:** commitar senha de conta real, usar fotos de recibos reais ou criar dados que
  contradigam o roteiro de avaliação.
- **Ponto de verificação:** teste o seed e o reset antes de seguir.

### M8.19 — Disponibilidade, cotas e runbook

- **O que:** garantir que o backend e o Gemini estejam disponíveis durante a janela e que a
  pessoa saiba o que fazer se algo cair.
- **Arquivos:** criar `.github/workflows/supabase-uptime.yml` (ou equivalente), atualizar
  `docs/RELEASE.md` e criar `docs/runbooks/avaliacao.md`.
- **Como:**
  1. Crie um check agendado que faça uma requisição leve autenticada ao Supabase (por exemplo,
     `GET /rest/v1/` com a anon key) a cada 6 horas ou diariamente durante a janela. Use secrets
     para URL/chave; não imprima a chave.
  2. Configure alertas de cota e orçamento no Google Cloud/Firebase para o Gemini e no Supabase
     para uso do projeto. Registre os limites e quem recebe o alerta.
  3. Teste uma restauração de backup em um projeto de teste e registre o tempo.
  4. Escreva o runbook: projeto pausado, cota esgotada, Auth indisponível, erro de RLS, perda de
     dados, como pausar a avaliação e como comunicar.
  5. Registre no guia o que o avaliador deve fazer se a conta/sync estiver indisponível.
- **Critérios de aceitação:**
  - [ ] O check agendado roda com sucesso e falha de forma visível se o backend responder erro.
  - [ ] Existem alertas de cota para Gemini e Supabase.
  - [ ] A restauração de backup foi testada e o tempo está no runbook.
  - [ ] O runbook cobre os incidentes listados e tem responsável definido.
  - [ ] O app continua utilizável offline com o backend fora.
- **Verificação:** executar o workflow manualmente, simular uma falha de URL, conferir alertas e
  seguir o runbook em um ensaio.
- **Não fazer:** usar a chave de serviço no workflow público, depender de ping manual ou ignorar
  a cota do Gemini.
- **Ponto de verificação:** rode o check e confira o runbook antes de seguir.

## 5. Fora do escopo

- Implementar as telas de conta, sync ou família: pertencem a M4/M6.
- Publicar na Play Store.
- Contratar plano pago sem decisão da pessoa.
- Criar um backend próprio ou proxy do Gemini; isso exigiria outro ADR.

## 6. Pegadinhas

- O projeto gratuito pode pausar; um ping semanal pode não bastar em uma janela longa. Use diário
  durante a avaliação e registre a decisão.
- O limite de e-mails do provedor embutido derruba o cadastro de vários avaliadores no mesmo dia.
- RLS testado só com um usuário não prova isolamento; teste com dois.
- A chave `anon` é pública por design; a `service_role` não é. Não confunda as duas.
- Backup sem teste de restauração não é garantia.
- O app offline-first não pode tratar falha de sync como perda de dados.

## 7. Commits sugeridos

```text
chore(supabase): configurar projeto e migrations da avaliacao   refs #n
chore(supabase): adicionar seed ficticio e contas demo          refs #n
ci(supabase): verificar disponibilidade e documentar runbook    refs #n
```

## 8. Para a pessoa revisar

- Criar o projeto, decidir o caminho de e-mail e cadastrar os secrets.
- Entrar com as duas contas de demonstração em aparelhos reais.
- Conferir alertas de cota e o status do projeto antes da avaliação.
- Ler o runbook e definir quem responde a um incidente durante a janela.
