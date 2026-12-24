# Spec — `feat/eventos/familia`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho G |
| Depende de | `feat/eventos/vincular-despesa`, `feat/eventos/tetos-e-metas`, `feat/familia/despesa-cada-um-registra` e `feat/familia/comprovantes-nuvem` (já na `main`) |
| Épico | Eventos |
| Issues | M9.15 (#278), M9.16 (#279), M9.17 (#280), M9.18 (#281) |
| Adequado para | Só com a pessoa no loop. O evento da família muda o que os outros membros veem, publica schema remoto com RLS e libera foto de recibo. |

## 1. Resultado esperado

Na aba Família, um membro ativo cria um evento da família, visível para os outros membros. A etapa usa "um paga por todos" ou "cada um registra a sua", ou aponta para uma despesa compartilhada que já existe, sem copiar o valor. A foto do recibo só sai do aparelho quando a despesa foi incluída nesse evento. Encerrar congela previsto, arrecadado e gasto para todos, sem uma segunda conta de quem deve.

## 2. Contexto

A seção 2.6 define um objeto só, com escopo pessoal ou família. O pessoal já está na aba Despesas, no aparelho, inclusive para o visitante. A família espera conta, os dois modos de despesa compartilhada e o envio de comprovante. Este branch coloca o escopo `FAMILIA` na aba Família, o schema remoto, a divisão na etapa, a foto restrita e o encerramento. Modelos prontos e "quem deve para quem" ficam de fora.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/familia`.
2. `docs/specs/M9/feat-eventos-modelo.md`, `feat-eventos-tela.md`, `feat-eventos-etapas.md`, `feat-eventos-vincular-despesa.md` e `feat-eventos-tetos-e-metas.md`.
3. `docs/specs/M6/feat-familia-despesa-um-paga-por-todos.md`, `feat-familia-despesa-cada-um-registra.md` e `feat-familia-comprovantes-nuvem.md`.
4. `domain/model/Event.kt`, `EventRules.kt`, `FamilyRules.kt`, `domain/repository/EventRepository.kt` e `data/repository/EventRepositoryImpl.kt`.
5. `data/local/EventSeriesDao.kt`, `EventStageEntity.kt`, `EventLinkDao.kt` e `AppDatabase.kt` (versão 15).
6. `ui/screens/family/FamilyScreen.kt`, `FamilyManageScreen.kt`, `FamilyManageViewModel.kt` e `ui/screens/family/expense/`.
7. `ui/screens/eventos/EventCreateScreen.kt`, `EventDetailScreen.kt`, `EventStageFormScreen.kt` e `OpenPersonalEvents.kt`.
8. `ui/screens/review/ReviewExpenseViewModel.kt` e `ui/screens/detail/ExpenseDetailViewModel.kt`.
9. `domain/remote/RemoteDataSource.kt`, `RemoteFamilyModels.kt`, `RemoteStorageDataSource.kt` e `data/repository/PaymentReceiptRepositoryImpl.kt`.
10. `supabase/migrations/20261218120000_family_schema.sql`, `20261218120100_family_rls.sql` e `20261220120000_receipts_bucket.sql`.
11. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`.
12. `docs/AVALIACAO.md`: seção 5.11, AV-110.

**Estado atual:** o Room está na versão 15. `EventScope.FAMILIA` e `event_stages.sharedExpenseId` já existem; `createPersonalSeries` grava só `PESSOAL` com `syncStatus = LOCAL`. `observePersonalSeries` lista só o pessoal. `unlinkFamily` apaga todos os vínculos das edições daquela família e ainda não é chamado ao sair. O detalhe da família lista despesas ativas e não lista evento. A revisão inclui a nota só em evento pessoal em aberto. A foto da despesa pessoal fica em `filesDir/receipts/` e o sync pessoal zera `receiptPhotoPath`. O comprovante da família sobe para o bucket `receipts` em `<familyId>/<paymentId>.jpg`. Família e membros são publicados no remoto para o RLS do Storage; o motor de sync pessoal não sobe evento. Duas contas no mesmo aparelho compartilham o Room. Não há tabela remota de evento. O banco local ainda não tem coluna nova para este branch.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, das issues e do código que já está na `main`.

- **Um objeto, dois escopos.** Série, edição, etapa, limite, vínculo e aporte continuam os mesmos. O escopo é `EventSeries.scope`. Não duplique tela pessoal com `if (familia)` espalhado: o detalhe, a etapa, o limite e o aporte reutilizam as telas de `ui/screens/eventos`, lendo o escopo da série.
- **Entrada.** No detalhe da família (`FamilyManageScreen`), seção **Eventos** e o botão **Criar evento**. A lista da aba Família não ganha o evento. A aba Despesas continua só com o pessoal.
- **Visitante.** A aba Família já explica que precisa de conta. Sem sessão, não há detalhe de família e não se cria evento da família. Evento pessoal continua sem conta.
- **Quem cria.** Membro `ACTIVE` daquela família. Visitante, membro `LEFT` e quem está fora da família não criam. Mensagem: `"Só um membro da família pode criar este evento."`
- **Quem vê.** Membro `ACTIVE` da `familyId` da série. Quem saiu, quem é de outra família e o visitante não veem. Evento pessoal não aparece na família.
- **Quem encerra e quem cancela.** Dono ou admin `ACTIVE`. Membro comum vê o evento e não vê **Encerrar** nem **Cancelar**. Mensagem: `"Só o dono ou um admin pode encerrar este evento."` A mesma regra vale para cancelar.
- **Quem mexe no plano.** Qualquer membro `ACTIVE` cria etapa, liga nota, define limite e registra aporte enquanto a edição aceita mudança. Encerrar e cancelar continuam restritos.
- **Formulário de criação.** O mesmo de `EventCreateScreen`: nome, começo, fim e recorrência. A rota ganha `familyId`. Sem `familyId`, continua `createPersonalSeries`. Com `familyId`, chama `createFamilySeries`.
- **`createFamilySeries`.** Grava série `FAMILIA`, `familyId` preenchido, `syncStatus = PENDING`, e a primeira edição `PLANEJANDO` na mesma `withTransaction`. Valida membro ativo, `EventRules.normalizeName`, `validateInterval` e `validateScope`.
- **Lista da família.** Séries `FAMILIA` daquela `familyId`, não excluídas, ordem de nome. Sem evento: `"Você ainda não tem um evento nesta família."` Vazio não é erro.
- **Detalhe.** Reusa `EventDetailRoute(seriesId)`. Se a série for `FAMILIA`, exige membro ativo. Série pessoal aberta por id continua no fluxo pessoal. Encerrado mostra os três congelados. A tela não calcula `"Fulano deve"`.
- **Schema remoto.** Tabelas no plural, iguais ao Room: `event_series`, `event_editions`, `event_stages`, `event_limits`, `event_links`, `event_contributions`. Sem `owner_id`. RLS: membro ativo da família da série lê e escreve. Série `PESSOAL` não entra no remoto. `anon` não lê. Funções no schema `private`, como em `family_rls.sql`.
- **Publicar e puxar.** Não entra no `SyncCoordinator` das despesas pessoais. Ao abrir o detalhe da família, publique família e membros (o mesmo mínimo do comprovante), envie as linhas `PENDING` do evento da família e puxe as linhas remotas visíveis para o Room. Evento pessoal permanece `LOCAL` e não chama essa publicação. Falha de rede mantém o Room; a tela mostra o local e a mensagem em português, sem apagar o que já estava.
- **Foto da despesa no evento.** Tabela remota `event_expense_photos`: `expense_id`, `family_id`, `edition_id`, `photo_path`, colunas de sync. Instantâneo mínimo para o outro membro ver estabelecimento, valor, data e a foto: `merchant_name`, `amount_cents`, `date`. A despesa pessoal em si não vai para a família.
- **Quando a foto sobe.** Só no ato explícito de incluir a despesa numa edição `FAMILIA`. Aí o JPEG local sobe para o bucket privado `event-receipts`, caminho `<familyId>/<expenseId>.jpg`, JPEG até 2 MB, URL assinada de 5 minutos na hora de mostrar. Sem policy de `update`. Sem bucket público. Evento pessoal não envia foto nem linha de evento. Despesa que ficou só na aba Despesas não sobe.
- **Quem abre a foto.** Membro ativo, pela URL assinada, e só se existir `event_expense_photos` daquela despesa numa edição da família. Estranho, `anon` e caminho adivinhado recebem recusa da policy. Desligar a nota, apagar o vínculo ou sair da família apaga o objeto remoto e a linha da foto. A despesa e o arquivo local de quem lançou permanecem.
- **Sair da família.** `FamilyManageViewModel.leave` e a remoção de membro chamam o desvínculo só das despesas daquela pessoa nas edições da família. Não apagam a despesa. `unlinkFamily(familyId)` continua existindo para o caso de a família inteira deixar de valer; não use essa chamada larga quando um membro só sai, senão o evento some para quem ficou.
- **Etapa da família.** O formulário oferece **Um paga por todos**, **Cada um registra a sua** e **Usar despesa já criada**. Os dois primeiros abrem o fluxo já existente de `FamilyExpenseCreate` / divisão / participantes, com o nome e o previsto da etapa, e gravam `sharedExpenseId` ao terminar. O terceiro lista as despesas compartilhadas da família e só grava o ponteiro. Não copia `amountCents` para a etapa.
- **Fonte do valor.** Com `sharedExpenseId`, a etapa mostra o valor atual de `shared_expenses`. Mudar a despesa compartilhada muda o que a etapa mostra. Sem ponteiro, a etapa da família ainda pode existir só com previsto, como a pessoal; ligar a divisão é o caminho normal deste branch.
- **Gasto da edição da família.** Soma das despesas pessoais vinculadas mais o valor atual de cada despesa compartilhada apontada por etapa, sem somar a mesma `sharedExpenseId` duas vezes. Cota e pagamento continuam só na despesa compartilhada. Não nasce segunda lista de quem deve. Encerrada devolve os três congelados, sem recalcular.
- **Previsto.** Continua a soma dos `plannedAmountCents` das etapas. O ponteiro não substitui o previsto.
- **Incluir nota.** Na revisão e no detalhe da despesa, a lista de eventos em aberto passa a incluir também os eventos `FAMILIA` das famílias em que a pessoa é membro ativo. Evento pessoal continua na lista. Encerrado e cancelado ficam de fora.
- **Encerrar e cancelar.** Reusam `closeEdition` e `cancelEdition`. Encerrar congela previsto, arrecadado e gasto e publica o congelado. Encerrada e cancelada recusam nota nova, etapa nova, limite novo, aporte novo e foto nova. Cancelar guarda o histórico. A tela da família não oferece **Abrir a próxima edição** neste branch.
- **Aporte da família.** Continua local neste branch, como o aporte pessoal. Não sobe foto de aporte. Arrecadado soma os aportes que já estão no Room do aparelho.
- **Texto.** Tudo o que a pessoa lê vem de `strings.xml`. Identificador de código em inglês. `require(...)` em português.
- **Room.** Sem coluna nova e sem migration. A versão continua 15. `sharedExpenseId` já existe. Foto remota e instantâneo da despesa incluída ficam no remoto e, no aparelho do outro membro, a foto baixa para `filesDir/event-receipts/<expenseId>.jpg`.
- **Sem dependência nova.**
- **Avaliação.** AV-110 cobre criar na família, etapa "um paga por todos", foto da despesa incluída, despesa pessoal sem foto para a família, e encerrar com os três números sem conta de acerto.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M9.15 — Criar evento na aba Família

- **O que:** no detalhe da família, permita criar um evento `FAMILIA` visível para os membros ativos. Visitante não cria. Evento pessoal não aparece para a família. Publique o schema remoto e o RLS.
- **Arquivos:** criar `docs/specs/M9/feat-eventos-familia.md` (este arquivo), `supabase/migrations/20261224120000_event_family_schema.sql`, `supabase/migrations/20261224120100_event_family_rls.sql`, `supabase/tests/event_family_rls_test.sql`, DTOs em `domain/remote/` (criar `RemoteEventModels.kt`), métodos em `RemoteDataSource` e `SupabasePostgrestDataSource`; alterar `EventRepository.kt`, `EventRepositoryImpl.kt`, `EventSeriesDao.kt`, `FakeEventRepository.kt`, `EventCreateRoute`, `EventCreateViewModel.kt`, `EventCreateScreen.kt`, `FamilyManageScreen.kt`, `FamilyManageViewModel.kt`, `NavGraph.kt`, `Routes.kt`, `strings.xml`, `ArchitectureTest.kt` e `supabase/README.md`. Testes do repositório, do `EventCreateViewModel` e do `FamilyManageViewModel`.
- **Como:**
  1. `observeFamilySeries(familyId)` observa séries `FAMILIA` daquela família, não excluídas, ordem de nome.
  2. `createFamilySeries(familyId, actorUserId, name, recurrence, startsAt, endsAt)` valida membro ativo e grava série e edição na mesma transação, com `PENDING`.
  3. `EventCreateRoute` ganha `familyId` opcional, padrão vazio. Vazio mantém o fluxo pessoal, sem sessão. Preenchido exige sessão e membro ativo.
  4. O detalhe da família lista os eventos e abre `EventDetailRoute`. Sem evento, o texto de vazio. **Criar evento** abre a criação com o `familyId`.
  5. A migration remota cria as seis tabelas, `event_expense_photos` pode esperar M9.17, índices, FKs e `set_updated_at`. Série `PESSOAL` é recusada no remoto por `check (scope = 'FAMILIA')`. RLS por `private.is_family_member` da família da série. Policy de insert/update/delete para membro ativo. Sem `anon`. Sem `using (true)`.
  6. `RemoteDataSource` ganha fetch/upsert das tabelas de evento da família, no mesmo estilo de `upsertFamilies`. O SDK fica em `data/remote`.
  7. Ao abrir o detalhe da família, publique e puxe os eventos daquela família. Falha de rede não apaga o Room.
  8. `ArchitectureTest` passa a aceitar sessão em `ui/screens/eventos`, porque o evento da família exige conta. O fluxo pessoal continua sem pedir login: `EventCreateViewModel` sem `familyId` não consulta `SessionManager` para gravar.
  9. Textos em `strings.xml`. Sem regra de permissão no composable.
- **Critérios de aceitação:**
  - [ ] A entrada fica na aba Família, não na aba Despesas.
  - [ ] Os membros veem o evento. Quem está fora da família não vê.
  - [ ] Visitante vê a explicação de que precisa de conta e não cria o evento.
  - [ ] Evento pessoal continua só no aparelho e não aparece para a família.
  - [ ] Qualquer membro ativo cria. Só dono ou admin encerra ou cancela. O código segue isso.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.data.repository.EventRepositoryImplTest"` e o teste do `EventCreateViewModel`. No emulador, duas contas: uma cria o evento no detalhe da família; a outra, membro, vê o evento; o visitante na aba Família não cria. Evento pessoal na aba Despesas não aparece na família.
- **Não fazer:** divisão da etapa (M9.16); foto (M9.17); encerrar na família além de reusar o botão já existente no detalhe (a restrição de papel entra aqui e o congelamento visível fecha em M9.18); sincronizar evento pessoal; duplicar `EventDetailScreen`.
- **Ponto de verificação:** os testes de repositório e de criação passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| membro ativo | família F, usuário membro | série `FAMILIA`, `familyId = F`, edição `PLANEJANDO`, `PENDING` |
| visitante | sem `actorUserId` | `"Só um membro da família pode criar este evento."`; nada gravado |
| outra família | membro de G tenta F | a mesma recusa |
| membro saiu | status `LEFT` | a mesma recusa |
| pessoal | `createPersonalSeries` | `PESSOAL`, `familyId` nulo, `LOCAL`; fora de `observeFamilySeries` |
| lista | duas séries da família F e uma pessoal | só as duas de F |
| nome vazio | `"   "` | `"Informe o nome do evento."` |
| RLS membro | `select` na série da família | a linha volta |
| RLS estranho | outra conta | zero linhas |
| RLS pessoal | insert remoto `PESSOAL` | recusado |
| `anon` | `select` | `42501` |

### M9.16 — Usar a divisão da família na etapa

- **O que:** na etapa do evento da família, ofereça os dois modos de despesa compartilhada ou o ponteiro para uma despesa que já existe. Cotas e pagamentos continuam na despesa compartilhada. Não copie o valor.
- **Arquivos:** alterar `EventStageFormScreen.kt`, `EventStageFormViewModel.kt`, `EventStageFormViewModelTest.kt`, `EventDetailScreen.kt`, `EventDetailViewModel.kt`, `EventRepository.kt`, `EventRepositoryImpl.kt`, `EventRules.kt`, `EventRulesTest.kt`, `FakeEventRepository.kt`, `NavGraph.kt`, `Routes.kt` e `strings.xml`. Reusar `FamilyExpenseCreateRoute` com `stageId` opcional, ou uma rota de escolha; confirmar no código o caminho mais curto que não duplique o formulário da despesa.
- **Como:**
  1. Se a série é `FAMILIA`, o formulário da etapa mostra o modo e **Usar despesa já criada**. Série pessoal não mostra isso e `sharedExpenseId` permanece nulo.
  2. **Usar despesa já criada** lista `observeExpenses(familyId)`. Confirmar grava `sharedExpenseId` e não altera `plannedAmountCents` com o valor da despesa.
  3. Um modo novo abre o fluxo de criar despesa compartilhada da família. Ao gravar a despesa, a etapa recebe o id. Voltar sem salvar não aponta a etapa.
  4. `saveStage` e `updateStage` recusam `sharedExpenseId` em série pessoal (`"Etapa pessoal não aponta para despesa da família."`) e recusam despesa de outra família (`"A despesa não pertence a esta família."`).
  5. O detalhe, com ponteiro, mostra o valor atual da despesa compartilhada e o modo. Toque abre `FamilyExpenseDetailRoute`. Sem segunda lista de cotas no evento.
  6. `EventRules.familySpentCents` soma notas pessoais vinculadas e o `amountCents` atual de cada `sharedExpenseId` distinto das etapas. `getTotals` da edição `FAMILIA` usa essa conta no gasto, salvo edição `ENCERRADO`, que devolve os congelados.
  7. Recorrência da próxima edição já copia `sharedExpenseId`. Não mude isso.
- **Critérios de aceitação:**
  - [ ] A etapa oferece "um paga por todos" e "cada um registra a sua".
  - [ ] As cotas e os pagamentos continuam sendo os da despesa compartilhada.
  - [ ] Quando a despesa compartilhada já existe, a etapa aponta para ela e não copia o valor.
  - [ ] Mudar o valor na despesa compartilhada muda o que a etapa mostra.
  - [ ] Não nasce uma segunda lista de quem deve.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.EventRulesTest"` e o teste do formulário da etapa. No emulador: uma etapa de cada modo, e uma etapa apontando para um aluguel da família já criado; alterar o valor do aluguel e conferir a etapa.
- **Não fazer:** "quem deve para quem" (`feat/familia/saldos-e-acertos`); rodízio de pagador; gravar o mesmo centavo na etapa e de novo como se fosse despesa pessoal; copiar `amountCents` para `plannedAmountCents`.
- **Ponto de verificação:** `EventRulesTest` e o teste do formulário passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| pessoal | série `PESSOAL` | formulário sem modo da família; `sharedExpenseId` nulo |
| um paga | etapa da família, modo `ONE_PAYS_FOR_ALL` | despesa compartilhada nesse modo; etapa aponta |
| cada um | modo `EACH_PAYS_OWN` | despesa nesse modo; etapa aponta |
| já existe | aluguel id A, valor 150000 | `sharedExpenseId = A`; `plannedAmountCents` inalterado |
| valor muda | aluguel passa a 160000 | a etapa mostra 160000 |
| gasto | nota pessoal 2000 + aluguel 150000 | gasto 152000 |
| duas etapas | as duas apontam para A | gasto soma A uma vez |
| outra família | despesa de G na etapa de F | `"A despesa não pertence a esta família."` |
| pessoal aponta | `sharedExpenseId` em série pessoal | `"Etapa pessoal não aponta para despesa da família."` |
| cotas | abrir a etapa apontada | abre o detalhe da despesa compartilhada; o evento não lista cota |

### M9.17 — Restringir a foto ao evento da família

- **O que:** mostre a foto do recibo aos membros somente se a despesa foi incluída no evento da família. Evento pessoal não envia. Sair da família desfaz o vínculo daquela pessoa e não apaga a despesa.
- **Arquivos:** criar migration `supabase/migrations/20261224120200_event_receipts_bucket.sql` e `supabase/tests/event_receipts_bucket_test.sql`; completar `event_expense_photos` se não tiver entrado em M9.15; criar repositório de foto do evento (interface em `domain/repository`, implementação em `data/repository`); alterar `EventRepositoryImpl.linkExpense` / `unlinkExpense`, `FamilyManageViewModel.leave` e a remoção de membro, `EventDetailScreen.kt`, `ReviewExpenseViewModel.kt`, `ExpenseDetailViewModel.kt`, `RemoteStorageDataSource` se faltar método, fakes, `strings.xml` e `docs/AVALIACAO.md`.
- **Como:**
  1. `linkExpense` em edição de série `FAMILIA`, depois de gravar o vínculo, publica o instantâneo e tenta o upload da foto se `receiptPhotoPath` local existir. Falha de upload não desfaz o vínculo; abrir o detalhe tenta de novo.
  2. `linkExpense` em série `PESSOAL` não publica foto nem linha remota de evento.
  3. O detalhe do evento da família mostra a foto das despesas incluídas. Sem inclusão, a foto não aparece para os outros membros.
  4. `unlinkExpense` em evento da família apaga objeto remoto e linha de `event_expense_photos`. A despesa local permanece.
  5. Sair ou ser removido desfaz só os vínculos das despesas daquela pessoa nas edições da família e apaga as fotos remotas correspondentes. Os outros membros continuam vendo o evento e as fotos que ainda estão vinculadas.
  6. Bucket `event-receipts`, privado, JPEG até 2 MB. Policy de `select`/`insert`/`delete`: membro ativo da pasta `<familyId>/` e existe `event_expense_photos` com aquele `expense_id` e `family_id`. Sem `update`. Sem `anon`. Estranho com caminho adivinhado não lê.
  7. A revisão e o detalhe da despesa listam eventos da família em aberto junto com os pessoais, para o ato explícito de incluir.
- **Critérios de aceitação:**
  - [ ] Membro da família vê a foto da despesa que foi incluída no evento.
  - [ ] Despesa pessoal que não foi incluída no evento não mostra a foto para a família.
  - [ ] Evento pessoal não envia foto nem dados para a família.
  - [ ] Sair da família desfaz o vínculo e não apaga a despesa no aparelho de quem a lançou.
  - [ ] Quem está fora da família não abre a foto por link adivinhado.
- **Verificação:** `./gradlew :app:testDebugUnitTest`. No emulador, duas contas: incluir uma despesa com foto no evento da família e conferir que o outro membro vê a foto; deixar outra despesa só na aba Despesas e conferir que a família não vê essa foto. Aplicar as migrations no projeto de avaliação antes do upload real.
- **Não fazer:** link público de compartilhamento (M7); enviar foto de evento pessoal; inferir liberação da foto só porque as duas pessoas estão na mesma família; tornar o bucket público.
- **Ponto de verificação:** os testes de vínculo, foto e RLS passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| incluir com foto | despesa com JPEG, evento da família | objeto `event-receipts/<familyId>/<expenseId>.jpg`; membro vê |
| não incluída | despesa com foto, sem vínculo | nenhum objeto; família não vê a foto |
| evento pessoal | vínculo em série `PESSOAL` | nenhum upload; nenhuma linha remota de evento |
| desligar | `unlinkExpense` | objeto e linha somem; despesa permanece |
| sair | membro A sai | vínculos e fotos das despesas de A somem; evento permanece para B |
| estranho | outra família, caminho adivinhado | policy recusa |
| `anon` | URL do objeto | recusa |
| upload falha | rede fora | vínculo gravado; nova tentativa ao abrir o detalhe |

### M9.18 — Encerrar a edição da família

- **O que:** encerre a edição da família, congele previsto, arrecadado e gasto para os membros e recuse nota nova e aporte novo. Cancelar guarda o histórico. A tela não calcula acerto.
- **Arquivos:** alterar `EventDetailViewModel.kt`, `EventDetailScreen.kt`, `EventDetailViewModelTest.kt`, `EventRepositoryImpl.kt`, `EventRules.kt` se a permissão de encerrar ainda não estiver pura, `FamilyRules` ou `EventRules` (`canCloseFamilyEdition`), `strings.xml` e `docs/AVALIACAO.md`.
- **Como:**
  1. `EventRules.canCloseFamilyEdition(role)` é verdadeiro só para `OWNER` e `ADMIN`.
  2. No detalhe de série `FAMILIA`, **Encerrar** e **Cancelar** só aparecem para dono ou admin, e só se `canAcceptExpense`. Membro comum não vê os botões. O repositório recusa a chamada mesmo assim.
  3. Encerrar chama `closeEdition`, publica os três congelados e o status. Os outros membros, ao puxar, veem os mesmos números.
  4. Encerrada e cancelada escondem incluir nota, etapa, limite, aporte e divisão nova. `linkExpense`, `saveStage`, `saveContribution` e apontar despesa compartilhada recusam com `"Este evento não aceita nota nova."`
  5. O detalhe mostra só previsto, arrecadado e gasto. Sem texto de quem deve. Sem soma extra de cotas em cima dos três números.
  6. Atualize AV-110 com o caminho: aba Família → família → **Criar evento** → etapa → incluir despesa com foto → **Encerrar**.
- **Critérios de aceitação:**
  - [ ] Encerrar congela previsto, arrecadado e gasto para todos os membros.
  - [ ] A edição encerrada não aceita nota nova nem aporte novo.
  - [ ] A tela não calcula nem registra "Fulano deve R$ X".
  - [ ] Cancelar guarda o histórico e também recusa nota nova.
  - [ ] Só dono ou admin encerra ou cancela.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador, encerrar com a conta do dono, conferir os três números na segunda conta e tentar lançar nota depois.
- **Não fazer:** `feat/familia/saldos-e-acertos`; somar cotas de novo em cima dos três números; reabrir edição; abrir a próxima edição da família neste branch.
- **Ponto de verificação:** os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| dono encerra | edição aberta, papel `OWNER` | `ENCERRADO`; três congelados gravados |
| admin encerra | papel `ADMIN` | o mesmo |
| membro | papel `MEMBER` | botões ocultos; `closeEdition` lança `"Só o dono ou um admin pode encerrar este evento."` |
| números | etapas 100+50, aporte 40, gasto 70 | previsto 150, arrecadado 40, gasto 70, congelados |
| outra conta | puxa depois de encerrar | os mesmos três números |
| nota depois | `linkExpense` em `ENCERRADO` | `"Este evento não aceita nota nova."` |
| aporte depois | `saveContribution` | a mesma recusa |
| cancelar | dono confirma **Cancelar** | `CANCELADO`; nome e histórico permanecem; sem nota nova |
| acerto | detalhe encerrado | nenhum `"deve R$"` |
| pessoal | evento `PESSOAL` | continua encerrando sem papel de família |

## 5. Fora do escopo

- Modelos prontos e sugestão por frase: `feat/eventos/modelos`.
- Quem deve para quem e registro de acerto: `feat/familia/saldos-e-acertos`.
- Pagador rotativo: backlog `feat/familia/pagador-rotativo`.
- Motor de sync contínuo da família e tempo real: backlog `feat/familia/tempo-real`. Aqui a publicação é ao abrir o detalhe e ao gravar.
- Abrir a próxima edição do evento da família na tela.
- Foto do aporte da família na nuvem.
- Link público da nota (M7).
- Lembrete novo da etapa da família. O lembrete pessoal já existe; este branch não cria canal.
- Editar nome ou datas do evento depois de criar.
- Apagar o evento na tela.

## 6. Pegadinhas

- Duplicar o detalhe com `if (familia)` em vez de ler `scope` da mesma série.
- Sincronizar evento pessoal, ou gravar série `PESSOAL` no remoto.
- Pedir login para evento pessoal. Sem `familyId`, a criação continua local.
- `ArchitectureTest` falha se `ui/screens/eventos` passar a importar sessão sem atualizar a lista permitida. Atualize o teste; não esconda a sessão atrás de reflexão.
- Duas contas no mesmo aparelho compartilham o Room. A segunda conta vê o evento local mesmo sem rede; a foto do outro membro, depois do upload, ainda depende do bucket e da migration no projeto de avaliação.
- Publicar evento sem publicar família e membros: o RLS falha, como no comprovante.
- `unlinkFamily(familyId)` apaga todos os vínculos da família. Na saída de um membro, desfaça só as despesas dessa pessoa.
- Copiar `amountCents` da despesa compartilhada para `plannedAmountCents`. A etapa aponta; a despesa é a fonte.
- Somar a mesma `sharedExpenseId` duas vezes no gasto.
- Somar cotas em cima de previsto, arrecadado e gasto.
- Inferir que a foto pode subir porque as pessoas estão na mesma família. Só o vínculo no evento da família libera.
- Gravar URL assinada no Room ou no Postgres.
- Policy do bucket só com `is_family_member`, sem exigir a linha de `event_expense_photos`: a foto de despesa não incluída vazaria.
- `fallbackToDestructiveMigration`. Este branch não sobe a versão do Room; se uma coluna nova parecer necessária, pare e registre, em vez de inventar migration.
- Literal de tela fora de `strings.xml`.
- `connectedDebugAndroidTest` desinstala o app. A conferência desta spec é manual, no emulador.
- Antes do primeiro `install`, copiar `databases/` e o APK instalado, com o app parado.
- A migration remota precisa estar no projeto de avaliação. Sem ela, o evento local no mesmo aparelho ainda aparece para a segunda conta; o outro aparelho e a foto na nuvem falham.

## 7. Commits sugeridos

```text
docs(eventos): spec do evento da família                 refs #278 #279 #280 #281
feat(eventos): criar evento da família e schema remoto   refs #278
feat(eventos): divisão da família na etapa               refs #279
feat(eventos): foto só da despesa incluída no evento     refs #280
feat(eventos): encerrar a edição da família              refs #281
docs(avaliacao): caso do evento da família               refs #278 #281
```

## 8. Para a pessoa revisar

- Aba Família → família → **Criar evento**: membro ativo grava; o outro membro vê; visitante não chega a criar. Aba Despesas → **Eventos** continua só com o pessoal.
- Etapa: os dois modos e o aluguel já criado. Mudar o valor do aluguel muda a etapa. Cotas continuam no detalhe da despesa compartilhada.
- Incluir no evento uma despesa com foto: o outro membro vê a foto. Despesa que ficou só em Despesas não mostra foto para a família. Caminho adivinhado no bucket não abre para estranho.
- Dono encerra: as duas contas veem os mesmos previsto, arrecadado e gasto. Membro comum não encerra. Nota nova e aporte novo são recusados. Não aparece quem deve.
- Sair da família: a despesa de quem saiu continua no aparelho dela; o evento segue para quem ficou.
- Onde um erro passaria despercebido: evento pessoal aparecendo na família; foto subindo sem inclusão; `unlinkFamily` largo apagando o evento dos outros; gasto copiado e depois divergente do aluguel; membro comum encerrando; soma de cotas no encerramento; visitante criando evento da família.
