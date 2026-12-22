# Spec — `feat/eventos/modelo`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho M |
| Depende de | `feat/cadastro-manual-despesa` (já na `main`) |
| Épico | Eventos |
| Issues | M9.1 (#264), M9.2 (#265), M9.3 (#266) |
| Adequado para | ZCode com a pessoa no loop. A migration do Room e o índice único do vínculo precisam de conferência. |

## 1. Resultado esperado

O app tem o modelo local do evento (série, edição, etapa, limite, vínculo e aporte), as regras puras da seção 2.6 e um repositório que grava o evento pessoal no aparelho, inclusive para o visitante, sem tela e sem sincronizar.

## 2. Contexto

A seção 2.6 define o evento como ocasião, não como segunda despesa. A nota continua sendo a prova do gasto. Este branch entrega só o núcleo de dados: a tela, as etapas na interface, o vínculo na revisão, teto na Home, recorrência automática, lembrete e família entram nos branches seguintes.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/modelo`.
2. `docs/specs/M6/feat-familia-modelo-de-dados.md`: tabelas no plural, UUID, centavos, colunas de sync e migration.
3. `app/src/main/java/com/oncheck/app/data/local/AppDatabase.kt`, `FamilyEntity.kt`, `SharedExpenseEntity.kt` e `di/DatabaseModule.kt`: versão 13, FKs e registro da migration.
4. `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt` e `app/schemas/`: o teste compara o banco migrado com o schema exportado.
5. `domain/model/FamilyRules.kt` e `data/repository/FamilyRepositoryImpl.kt`: regra pura e repositório com `withTransaction` e `require` em português.
6. `app/src/test/java/com/oncheck/app/data/repository/FamilyRepositoryImplTest.kt`: Room em memória.

**Estado atual:** o Room está na versão 13, com despesas, categorias, itens, notificações, família e o link de compartilhar nota. Não existe tabela de evento. Identificadores de código ficam em inglês; o texto de erro, em português.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap e do padrão que o projeto já usa.

- **Seis tabelas, no plural,** como `expenses`: `event_series`, `event_editions`, `event_stages`, `event_limits`, `event_links`, `event_contributions`. O diagrama da seção 2.6 usa o singular; o banco segue o plural.
- **Ids** são UUID em texto. Dinheiro é `Long` de centavos, nunca `Double`. Datas são epoch millis.
- **Série:** `name`, `scope` (`PESSOAL` ou `FAMILIA`), `familyId` opcional, `recurrence` (`UNICA`, `MENSAL` ou `ANUAL`). Neste branch o escopo pessoal exige `familyId` nulo. `FAMILIA` já existe no enum; criar série da família fica em M9.15.
- **Edição:** `seriesId`, `startsAt`, `endsAt`, `status` (`PLANEJANDO`, `EM_ANDAMENTO`, `ENCERRADO`, `CANCELADO`). Encerrada guarda `frozenPlannedCents`, `frozenRaisedCents` e `frozenSpentCents`. Cancelada guarda o histórico e não congela de novo.
- **Etapa:** `editionId`, `name`, `plannedAmountCents`, `dueAt`, `status` (`PLANEJADA`, `COM_NOTA`, `PAGA`), `sharedExpenseId` opcional. O ponteiro para despesa compartilhada fica nulo até M9.16. Não copie o valor de `shared_expenses`.
- **Limite:** `editionId`, `kind` (`TETO` ou `META`), `amountCents`, `categoryId` opcional. `categoryId` nulo é o evento inteiro. Teto e meta podem coexistir, inclusive os dois no evento inteiro e os dois na mesma categoria.
- **Vínculo:** `expenseId` é a chave primária, então uma despesa entra em no máximo uma edição. `editionId` obrigatório, `stageId` opcional. A nota entra inteira: o vínculo não guarda valor parcial nem item.
- **Aporte:** `editionId`, `amountCents`, `photoPath` opcional. Não é despesa e não entra no total do mês.
- **Sync em toda tabela nova:** `createdAt`, `updatedAt`, `deletedAt`, `syncStatus` (`LOCAL`, `PENDING`, `SYNCED`). Evento pessoal grava `LOCAL` e não chama `SyncTrigger`. O domínio não carrega essas colunas.
- **Exclusão da série e da edição** é lógica (`deletedAt`). Vínculo, ao apagar a edição ou a série, sai de verdade (`DELETE`), para a despesa poder entrar em outra edição e o índice único continuar valendo. A despesa permanece.
- **FK:** filhas da série e da edição usam `onDelete = CASCADE`. `event_series.familyId` referencia `families` com `SET NULL`. `event_links.expenseId` referencia `expenses` com `CASCADE` só no `DELETE` físico; a lixeira da despesa é lógica e não dispara essa FK. `event_links.stageId` usa `SET NULL`. `event_stages.sharedExpenseId` referencia `shared_expenses` com `SET NULL`.
- **Nome** da série e da etapa: 1 a 60 caracteres depois do `trim`. Intervalo: `endsAt >= startsAt`. Valor de limite, previsto e aporte: `>= 0`.
- **Previsto** é a soma dos `plannedAmountCents` das etapas. Sem etapa, é zero. **Arrecadado** é a soma dos aportes. **Gasto** é a soma do `amountCents` das despesas vinculadas. Encerrada devolve os três valores congelados.
- **Teto estourado** não impede gravar o vínculo nem a despesa. A regra devolve quanto passou; a mensagem em português fica para a tela (M9.11).
- **Encerrar e cancelar** recusam nota nova, etapa nova, limite novo e aporte novo. Encerrar só a partir de `PLANEJANDO` ou `EM_ANDAMENTO`. Cancelar idem. `ENCERRADO` e `CANCELADO` não reabrem neste branch.
- **Próxima edição:** só série `MENSAL` ou `ANUAL`, e só se a edição atual estiver `ENCERRADO`. Copia etapas com `dueAt`, `startsAt` e `endsAt` deslocados (`plusMonths(1)` ou `plusYears(1)` em `ZoneId.systemDefault()`), status `PLANEJADA`, sem vínculos e sem aportes. `UNICA` recusa.
- **Sair da família** só desfaz o vínculo das edições daquela família. Não apaga despesa. A chamada de UI fica em M9.15; a regra e o repositório já expõem `unlinkFamily`.
- **Visitante** grava no mesmo `oncheck.db`, sem conta e sem `ownerId` nas tabelas de evento.
- **Não há schema remoto** neste branch. Evento pessoal não vai para o Supabase.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M9.1 — Criar as entidades locais do evento

- **O que:** crie as seis entidades, os DAOs, a migration 13 → 14 e o schema exportado, sem apagar dado antigo.
- **Arquivos:** criar modelos em `domain/model/Event.kt`; criar entidades e DAOs em `data/local/`; alterar `AppDatabase.kt` e `di/DatabaseModule.kt`; o schema `app/schemas/.../14.json` sai do compilador; estender `MigrationTest.kt`.
- **Como:**
  1. Suba `version` para 14. Registre `MIGRATION_13_14`. Não use `fallbackToDestructiveMigration`.
  2. Colunas, FKs e índices como na seção 3. Índice em `seriesId`, `editionId`, `familyId`, `updatedAt`. Índice único em `event_links.expenseId` (já é PK) e em `(editionId, kind, categoryId)` — no SQLite dois `categoryId` nulos não colidem; o repositório impede o segundo limite do evento inteiro com o mesmo `kind`.
  3. A migration cria as tabelas vazias e preserva `expenses`. O SQL tem de bater com o schema que o Room exporta.
  4. DAO expõe observar (sem linha com `deletedAt`, e no vínculo só se a edição não estiver excluída), buscar por id, inserir, atualizar e, na série e na edição, marcar exclusão lógica. O DAO do vínculo tem `deleteByExpenseId`, `deleteByEditionId` e `findByExpenseId`.
- **Critérios de aceitação:**
  - [ ] Série, edição, etapa, limite, vínculo e aporte existem.
  - [ ] O limite é teto ou meta, do evento inteiro ou de uma categoria dentro dele.
  - [ ] O escopo distingue `PESSOAL` e `FAMILIA`, e a família começa nula.
  - [ ] A `version` do banco sobe, a migration está registrada e o schema foi exportado.
  - [ ] Não há `fallbackToDestructiveMigration`.
  - [ ] Dinheiro está em centavos (`Long`).
  - [ ] A migration preserva uma despesa da versão 13 e as tabelas novas são legíveis de volta.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.data.local.MigrationTest"` e `./gradlew :app:assembleDebug`.
- **Não fazer:** regras de domínio (M9.2), repositório (M9.3), tela.
- **Ponto de verificação:** o teste de migration passa antes de seguir.

### M9.2 — Extrair as regras de domínio do evento

- **O que:** implemente as regras da seção 2.6 em `EventRules`, com a tabela de casos abaixo.
- **Arquivos:** criar `domain/model/EventRules.kt` e `app/src/test/java/com/oncheck/app/domain/model/EventRulesTest.kt`.
- **Como:** sem Android, Room, Hilt ou Supabase. `IllegalArgumentException` com as mensagens da tabela. Dinheiro só em `Long`. Datas com `java.time` e `ZoneId.systemDefault()`.

| Função | Entrada | Saída |
|---|---|---|
| `normalizeName` | `"  Viagem  "` | `"Viagem"` |
| `normalizeName` | vazio | `"Informe o nome do evento."` |
| `normalizeName` | 61 caracteres | `"O nome do evento deve ter no máximo 60 caracteres."` |
| `normalizeStageName` | vazio | `"Informe o nome da etapa."` |
| `validateScope` | `PESSOAL`, `familyId = null` | ok |
| `validateScope` | `PESSOAL`, família preenchida | `"Evento pessoal não pertence a uma família."` |
| `validateScope` | `FAMILIA`, `familyId = null` | `"Informe a família do evento."` |
| `validateInterval` | fim antes do começo | `"O fim do evento não pode ser antes do começo."` |
| `requireNonNegative` | `-1` | `"O valor não pode ser negativo."` |
| `canAcceptExpense` | `PLANEJANDO` ou `EM_ANDAMENTO` | verdadeiro |
| `canAcceptExpense` | `ENCERRADO` ou `CANCELADO` | falso; `requireAcceptsExpense` lança `"Este evento não aceita nota nova."` |
| `requireWholeExpense` | vínculo com o `amountCents` da despesa | ok |
| `requireWholeExpense` | valor diferente do da despesa | `"A nota entra inteira no evento."` |
| `requireSingleEdition` | despesa sem vínculo | ok |
| `requireSingleEdition` | despesa já ligada a outra edição | `"Esta despesa já está em outro evento."` |
| `ceilingOverage` | gasto 150, teto 100 | `50` |
| `ceilingOverage` | gasto 80, teto 100 | `0` |
| `canSaveDespiteCeiling` | qualquer estouro | verdadeiro |
| `totals` | etapas 100+50, aportes 40, gastos 70 | previsto 150, arrecadado 40, gasto 70 |
| `totals` | edição `ENCERRADO` com congelados 10/20/30 | 10, 20, 30, mesmo com outras listas |
| `monthTotalCents` | despesas 100 e 50, aportes 40 | `150` (aporte fora) |
| `shiftInstant` | 31/01/2026, `MENSAL` | 28/02/2026 (ou 29 em ano bissexto) no mesmo horário local |
| `nextEditionPlan` | série `UNICA` | `"Série única não gera outra edição."` |
| `nextEditionPlan` | edição ainda `EM_ANDAMENTO` | `"Encerre a edição atual antes de abrir a próxima."` |
| `nextEditionPlan` | `MENSAL`, encerrada, duas etapas | duas etapas novas, `PLANEJADA`, datas +1 mês, ids novos, sem vínculo |
| `unlinkDeletesExpense` | apagar evento ou sair da família | falso |

- **Critérios de aceitação:**
  - [ ] Uma despesa entra em no máximo uma edição, e a nota entra inteira.
  - [ ] Estourar o teto não impede salvar.
  - [ ] Apagar o evento, ou sair da família, só desfaz o vínculo.
  - [ ] Encerrar congela os números. Cancelar guarda o histórico. Os dois recusam nota nova.
  - [ ] A edição seguinte de uma série copia as etapas com as datas deslocadas e sem os recibos.
  - [ ] Previsto, arrecadado e gasto estão definidos. Aporte não entra no total do mês.
  - [ ] A despesa continua contando uma vez no mês, pela data dela.
  - [ ] Os arquivos não importam Android, Hilt nem Supabase.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.EventRulesTest"`. O teste falha se a regra for invertida.
- **Não fazer:** persistência (M9.3), telas, lembrete (M9.13), segunda conta de "quem deve".
- **Ponto de verificação:** `EventRulesTest` passa antes de seguir.

### M9.3 — Implementar o repositório do evento

- **O que:** exponha criar, ler, atualizar e apagar série, edição, etapa, limite, vínculo e aporte, com escrita composta em transação.
- **Arquivos:** criar `domain/repository/EventRepository.kt` e `data/repository/EventRepositoryImpl.kt`; ligar em `RepositoryModule` e `DatabaseModule`; criar `EventRepositoryImplTest` e `EventDaoTest` com Room em memória.
- **Como:**
  1. `createPersonalSeries` grava a série `PESSOAL`, `familyId` nulo, `syncStatus = LOCAL`, e a primeira edição `PLANEJANDO` na mesma `withTransaction`.
  2. Toda escrita composta (`createPersonalSeries`, `deleteSeries`, `deleteEdition`, `closeEdition`, `openNextEdition`, `linkExpense`, `unlinkFamily`) fica dentro de `withTransaction`.
  3. `deleteEdition` e `deleteSeries` marcam a exclusão lógica, apagam os vínculos das edições atingidas e não apagam a despesa. Etapas, limites e aportes somem da observação porque a edição está excluída; as linhas filhas podem permanecer com a edição.
  4. `linkExpense` recusa segunda edição, nota parcial, edição encerrada ou cancelada, etapa de outra edição e despesa inexistente. Estouro de teto grava mesmo assim.
  5. `closeEdition` calcula previsto, arrecadado e gasto, grava os três congelados e muda o status para `ENCERRADO`.
  6. `openNextEdition` usa `EventRules.nextEditionPlan` e grava a nova edição e as etapas copiadas na mesma transação.
  7. `unlinkFamily` apaga os vínculos das edições das séries daquela família e não apaga despesa.
  8. Observar série pessoal lista `scope = PESSOAL` e `deletedAt` nulo, sem exigir usuário.
  9. Mensagens: as de `EventRules`, mais `"Evento não encontrado."`, `"Edição não encontrada."`, `"Etapa não encontrada."`, `"Despesa não encontrada."`, `"Já existe um limite deste tipo neste evento."`, `"A etapa não pertence a esta edição."`, `"Informe o começo e o fim do evento."`.
- **Critérios de aceitação:**
  - [ ] Criar, ler, atualizar e apagar série, edição, etapa, limite, vínculo e aporte passam pelo repositório.
  - [ ] Escritas compostas ficam dentro de `withTransaction`.
  - [ ] Apagar a edição remove vínculo e etapas, e não apaga a despesa.
  - [ ] O índice impede duas edições para a mesma despesa.
  - [ ] Visitante grava no banco local, sem conta.
  - [ ] `require(...)` usa mensagem em português.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`.
- **Não fazer:** tela (M9.4), sincronização, schema remoto, segundo banco.
- **Ponto de verificação:** os três comandos passam.

## 5. Fora do escopo

- Lista, detalhe e criar evento na aba Despesas: `feat/eventos/tela`.
- CRUD de etapa na tela: `feat/eventos/etapas`.
- Ligar a nota na revisão: `feat/eventos/vincular-despesa`.
- Aviso de teto na interface e aporte com foto: `feat/eventos/tetos-e-metas`.
- Abrir a próxima edição sozinha: `feat/eventos/recorrencia`. A regra de cópia já existe.
- Lembrete da etapa: `feat/eventos/lembretes`.
- Limite mensal na Home: `feat/eventos/orcamento-mensal`.
- Evento da família, RLS e sync: `feat/eventos/familia`.
- Roteiro em `docs/AVALIACAO.md`: nada aqui aparece para o avaliador.

## 6. Pegadinhas

- `fallbackToDestructiveMigration` apaga as despesas de quem já usa o app.
- O teste de migration no Windows usa o `MigrationTestHelper` que já está em `MigrationTest`; não troque pelo construtor que compara caminho com `/`.
- Room exporta o schema no `ksp`. A migration que não bate com `14.json` falha em `runMigrationsAndValidate`.
- Índice único em `expenseId` com exclusão lógica do vínculo impediria religar a nota. Por isso o vínculo é apagado de verdade.
- Dois `NULL` no SQLite não violam índice único. O segundo teto do evento inteiro tem de ser recusado no repositório.
- Não copie `shared_expense` para o evento pessoal. Aporte não é despesa.
- Não abra um segundo banco. O teste de DAO usa Room em memória.
- `ENCERRADO` congela os números gravados; recalcular depois de uma edição da despesa mudaria o passado.

## 7. Commits sugeridos

```text
docs(eventos): spec do modelo do evento          refs #264 #265 #266
feat(eventos): entidades locais e migration      refs #264
feat(eventos): regras de domínio do evento       refs #265
feat(eventos): repositório local do evento       refs #266
```

## 8. Para a pessoa revisar

- A migration 13 → 14 preserva despesa e família e cria as seis tabelas.
- O índice de `event_links.expenseId` impede a mesma nota em duas edições.
- Encerrar grava previsto, arrecadado e gasto; cancelar não aceita nota nova e mantém o histórico.
- Não há tela neste branch. O que dá para conferir sem emulador são os testes de migration, de regra, de DAO e de repositório.
