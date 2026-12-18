# Spec — `feat/familia/modelo-de-dados`

| | |
|---|---|
| Fase | M6 · Prioridade P1 · Tamanho G |
| Depende de | `refactor/modelo-de-dados-sync` e `feat/contas/schema-remoto` (já na `main`) |
| Épico | Família |
| Issues | M6.1 (#186), M6.2 (#187), M6.3 (#188), M6.4 (#189) |
| Adequado para | ZCode com a pessoa no loop. A migration, o RLS e a divisão em centavos são sensíveis; a pessoa confere as políticas e a tabela de casos. |

## 1. Resultado esperado

O app tem o modelo local e remoto da Família (família, membro, convite, despesa compartilhada, ciclo, cota e pagamento), com RLS que só deixa membro ativo ver e escrever na própria família, regras puras de divisão e permissão, e repositórios testáveis com fakes.

## 2. Contexto

A seção 2.3 do roadmap separa recorrência, quem registra o pagamento e quem pode registrar. O prazo e o status ficam no ciclo, não na despesa. Este branch entrega só o modelo: a tela, o convite aberto por quem ainda não é membro, a geração de cotas ao pagar e o motor de sync entram nos branches seguintes.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.3 e o bloco `feat/familia/modelo-de-dados`.
2. `app/src/main/java/com/oncheck/app/data/local/AppDatabase.kt`, `ExpenseEntity.kt`, `NotificationEntity.kt` e `di/DatabaseModule.kt`: versão do Room, colunas de sync e como a migration é registrada.
3. `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt` e `app/schemas/`: o teste compara o banco migrado com o schema exportado.
4. `supabase/migrations/20261209120000_create_remote_schema.sql`, `20261209120100_enable_rls.sql`, `20261209120200_keys_indexes_updated_at.sql` e `supabase/tests/rls_test.sql`: formato de tabela, policy, `pgTAP` e o que não pode voltar (`using (true)`, policy para `anon`).
5. `app/src/main/java/com/oncheck/app/data/sync/ExpenseSyncMapping.kt` e `domain/remote/RemoteSyncModels.kt`: timestamp, centavos e DTO de escrita que envia nulo de propósito.
6. `domain/model/CategoryRules.kt` e `data/repository/NotificationRepositoryImpl.kt`: regra pura e repositório que valida em português.

**Estado atual:** o Room está na versão 9, com `expenses`, `categories`, `expense_items` e `notifications`. O Supabase tem `profiles`, `categories` e `expenses`, RLS por dono e `delete_account()`. Não existe tabela de família. Identificadores de código ficam em inglês; o texto de erro, em português.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Sete tabelas, no plural,** como `expenses`: `families`, `family_members`, `family_invites`, `shared_expenses`, `shared_expense_cycles`, `shares`, `payments`. O diagrama da seção 2.3 usa o singular; o banco segue o plural que o projeto já usa.
- **Papéis gravados `OWNER`, `ADMIN`, `MEMBER`.** Na interface futura: Dono, Admin, Membro. A situação do membro é `ACTIVE` ou `LEFT`. Convite não é linha de membro.
- **Convite** tem código, validade, quem criou e status `PENDING`, `ACCEPTED`, `DECLINED`, `EXPIRED` ou `REVOKED`.
- **Despesa compartilhada** guarda título, valor em centavos, recorrência (`ONCE` ou `MONTHLY`), dia de vencimento (só na mensal), modo (`ONE_PAYS_FOR_ALL` ou `EACH_PAYS_OWN`), permissão de registro (`CREATOR_ONLY`, `ALL_MEMBERS`, `SPECIFIC_MEMBERS`) e forma de divisão (`EQUAL`, `BY_AMOUNT`, `BY_PERCENT`). O dia de vencimento é a regra da despesa; o prazo de cada mês fica no ciclo. Não existe tabela de "membros específicos": o conjunto entra na regra pura e a persistência dessa lista fica em M6.26.
- **Valor.** Em "um paga por todos", `amountCents` é o total a dividir. Em "cada um paga a sua", é o valor por pessoa.
- **Ciclo** tem competência (`competenceYear` + `competenceMonth`), `dueAt` e status `OPEN`, `OVERDUE` ou `PAID`. Uma despesa única também tem ciclo. Não copie prazo nem status para a despesa.
- **Cota** é o valor já calculado de um membro naquele ciclo (`PENDING` ou `PAID`). **Pagamento** é quem pagou, quanto, quando e o caminho do comprovante.
- **Sync em toda tabela nova:** `createdAt`, `updatedAt`, `deletedAt`, `syncStatus` (`LOCAL`, `PENDING`, `SYNCED`). Exclusão deste branch é lógica. O domínio não carrega essas colunas; a entidade e o DTO remoto carregam.
- **Ids** são UUID em texto no Room e `uuid` no Postgres. Dinheiro é `Long` / `bigint` de centavos, nunca `Double`.
- **Quem criou a despesa, o convite e quem aceitou** são UUID sem FK para `auth.users`, para a exclusão da conta não apagar despesa compartilhada de outra família. `families.creator_id` e `family_members.user_id` referenciam `auth.users` com `on delete cascade`: apagar a conta apaga as famílias que a pessoa criou e as participações dela. Cotas e pagamentos ligados à linha de membro caem junto. Sair da família no app não apaga a linha: muda o status para `LEFT`.
- **RLS** usa funções `security definer` no schema `private` (fora da API do PostgREST) para ler `family_members` sem recursão. Não há policy `using (true)` nem grant para `anon`.
- **Quem escreve o quê no servidor.** Membro ativo lê a própria família. Dono e admin editam a família; só o dono apaga. O dono insere admin ou membro; o admin insere só membro; o criador entra como `OWNER` na primeira linha. Dono e admin gerem convite. Qualquer membro ativo cria despesa com `created_by` igual a si. Alterar despesa, ciclo ou cota: o criador da despesa, o dono ou o admin. Pagamento: o próprio membro, ou dono, admin ou criador da despesa. A permissão `CREATOR_ONLY` / `SPECIFIC_MEMBERS` da recorrência é regra de domínio; o RLS deste branch não a repete.
- **Convite para quem ainda não é membro** não tem policy de leitura. O RPC que mostra "Fulano te convidou" fica em M6.9. Sem isso, um `select` aberto em `family_invites` vaza códigos.
- **Centavos da divisão igual** vão para os primeiros participantes, na ordem recebida. Percentual usa resto maior (método de Hamilton); empate fica com quem veio antes. 100% é 10.000 basis points.
- **Status do ciclo.** `PAID` não reabre. Com todas as cotas `PAID` (e ao menos uma), vai para `PAID`. Senão, `now > dueAt` é `OVERDUE`; caso contrário, `OPEN`. `OVERDUE` volta a `OPEN` se o prazo passar a ser futuro.
- **Sair e remover.** Remover membro é bloqueado se ele tem cota pendente, se o alvo é o dono, se quem age é membro, ou se um admin tenta remover outro admin. Sair é permitido para admin e membro; o dono só sai se não for o único dono. Cota pendente avisa, mas não bloqueia a saída. Só o dono muda papel, e ninguém vira dono por essa regra.
- **Repositório local não chama o Supabase nem o `SyncTrigger`.** O mapper existe e é testado; ligar a família no motor de sync fica para o branch que começar a sincronizar esses dados. `syncStatus` local nas escritas é `PENDING`.
- **Foto e comprovante** são texto e fazem a ida e a volta no mapper. Upload de bucket não entra aqui.

## 4. Tarefas

### M6.1 — Criar as entidades locais da Família

- **O que:** crie as sete entidades, os DAOs, a migration 9 → 10 e o schema exportado, sem apagar dado antigo.
- **Arquivos:** criar as entidades e DAOs em `app/src/main/java/com/oncheck/app/data/local/`; criar os enums e os modelos em `domain/model/`; alterar `AppDatabase.kt` e `di/DatabaseModule.kt`; o schema `app/schemas/.../10.json` sai do compilador; estender `MigrationTest.kt`.
- **Como:**
  1. Suba `version` para 10. Registre `MIGRATION_9_10`. Não use `fallbackToDestructiveMigration`.
  2. Colunas e FKs como na seção 3. Filhas usam `onDelete = CASCADE`. Índice único em `(familyId, userId)`, `(code)`, `(sharedExpenseId, competenceYear, competenceMonth)` e `(cycleId, memberId)`.
  3. A migration cria as tabelas vazias e preserva `expenses`. O SQL tem de bater com o schema que o Room exporta, senão `MigrationTestHelper` falha.
  4. DAO expõe observar (sem linha com `deletedAt`), buscar por id (inclusive excluída), inserir, atualizar e marcar exclusão lógica (`deletedAt`, `updatedAt`, `syncStatus = PENDING`).
- **Critérios de aceitação:**
  - [ ] As sete entidades existem, com os campos da seção 3.
  - [ ] A migration preserva uma despesa da versão 9 e as tabelas novas são legíveis de volta.
  - [ ] FKs e índices refletem o diagrama.
  - [ ] O schema 10 está em `app/schemas/`.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.data.local.MigrationTest"`.
- **Não fazer:** schema remoto, regra de divisão, tela.
- **Ponto de verificação:** o teste de migration passa antes de seguir.

### M6.2 — Criar o schema remoto e o RLS da Família

- **O que:** crie as mesmas tabelas no Postgres, com RLS por membro ativo, e cubra dono, admin, membro e não membro com pgTAP.
- **Arquivos:** criar `supabase/migrations/20261218120000_family_schema.sql` e `supabase/migrations/20261218120100_family_rls.sql`; criar `supabase/tests/family_schema_test.sql` e `supabase/tests/family_rls_test.sql`; atualizar a lista de migrations em `supabase/README.md`.
- **Como:**
  1. Tipos: `uuid`, `bigint` de centavos com `>= 0`, `timestamptz`, `text` com `check` nos enums da seção 3. `sync_status` aceita `LOCAL`, `PENDING`, `SYNCED` e o padrão remoto é `SYNCED`.
  2. `ONCE` exige `due_day` nulo; `MONTHLY` exige `due_day` de 1 a 31. Nome de 1 a 60, título de 1 a 80, código de convite de 1 a 32 só com letras e números. Competência com mês de 1 a 12 e ano de 2000 a 2100.
  3. Reuse `public.set_updated_at()`. FKs como na seção 3. Índice único nas mesmas chaves naturais e índice de `updated_at` para sync futuro.
  4. Funções em `private`, `security definer`, `search_path` vazio: `is_family_member`, `family_member_role`, `family_creator`, e as que travam `family_id` / `user_id` / `created_by` no update. `revoke` de `public` e `anon`; `grant execute` só para `authenticated`. O schema `private` não entra em `api.schemas`.
  5. Quatro policies por tabela (`select`, `insert`, `update`, `delete`) para `authenticated`, no formato `(select auth.uid())`. `revoke all` de `anon` e `public`. Sem policy para `anon`.
- **Critérios de aceitação:**
  - [ ] As tabelas remotas correspondem às entidades locais.
  - [ ] Membro ativo lê a família; estranho não lê nem escreve.
  - [ ] Dono cria a família e os membros; admin edita o nome e não apaga a família nem promove papel; membro não edita a família nem cria convite; membro registra pagamento da própria linha e não da linha de outro.
  - [ ] `anon` recebe `42501`.
  - [ ] `supabase db reset` aplica tudo do zero.
- **Verificação:** `npx --yes supabase@3.5.0 db reset` e `npx --yes supabase@3.5.0 test db`.
- **Não fazer:** RPC de aceite de convite, bucket de comprovante, alterar `delete_account()` além do efeito de cascade já descrito.
- **Ponto de verificação:** os testes pgTAP passam antes de seguir. Se o Docker não estiver no ar, registre a pendência com a mensagem exata; não pule o arquivo de teste.

### M6.3 — Extrair as regras de domínio da Família

- **O que:** implemente divisão, status do ciclo e permissão em classes puras, com a tabela de casos abaixo.
- **Arquivos:** criar `domain/model/ShareSplit.kt`, `CycleRules.kt` e `FamilyRules.kt`; testes em `app/src/test/java/com/oncheck/app/domain/model/`.
- **Como:** sem Android, Room, Hilt ou Supabase. `IllegalArgumentException` com as mensagens da tabela. Dinheiro só em `Long`.

Divisão (`ShareSplit`):

| Função | Entrada | Saída |
|---|---|---|
| `divideEqually` | 100, `[a,b,c]` | 34, 33, 33 |
| `divideEqually` | 10, `[a,b]` | 5, 5 |
| `divideEqually` | 1, `[a,b,c]` | 1, 0, 0 |
| `divideEqually` | 0, `[a]` | 0 |
| `divideEqually` | lista vazia | "Informe ao menos um participante." |
| `divideEqually` | valor negativo | "O valor não pode ser negativo." |
| `divideEqually` | id repetido | "Participante repetido na divisão." |
| `divideByAmount` | total 100, cotas 40 e 60 | devolve as mesmas cotas |
| `divideByAmount` | total 100, cotas 40 e 50 | "A soma das cotas deve ser igual ao total." |
| `divideByPercent` | 100, 3334 / 3333 / 3333 | 34, 33, 33 |
| `divideByPercent` | 10, 100 / 9900 | 0, 10 |
| `divideByPercent` | 1, 5000 / 5000 | 1, 0 |
| `divideByPercent` | soma diferente de 10.000 | "O percentual deve fechar 100%." |

Ciclo (`CycleRules.nextStatus`):

| Atual | Agora e prazo | Cotas | Resultado |
|---|---|---|---|
| `OPEN` | antes do prazo | nenhuma `PAID` | `OPEN` |
| `OPEN` | depois do prazo | pendente | `OVERDUE` |
| `OPEN` ou `OVERDUE` | qualquer | todas `PAID` | `PAID` |
| `OVERDUE` | prazo no futuro | pendente | `OPEN` |
| `PAID` | depois do prazo | pendente | `PAID` |
| lista vazia | depois do prazo | — | não está quitado; segue aberto ou atrasado |

`canTransition` permite `OPEN` ↔ `OVERDUE`, ambos → `PAID`, e `PAID` → `PAID`. Recusa sair de `PAID`.

Permissão (`FamilyRules`), ator com status `LEFT` nunca registra:

| Modo | Recorrência | Permissão | Quem pode registrar |
|---|---|---|---|
| `EACH_PAYS_OWN` | qualquer | ignorada | só o próprio pagador, se `ACTIVE` |
| `ONE_PAYS_FOR_ALL` | `ONCE` | ignorada | qualquer membro `ACTIVE` |
| `ONE_PAYS_FOR_ALL` | `MONTHLY` | `CREATOR_ONLY` | só o criador da despesa |
| `ONE_PAYS_FOR_ALL` | `MONTHLY` | `ALL_MEMBERS` | qualquer membro `ACTIVE` |
| `ONE_PAYS_FOR_ALL` | `MONTHLY` | `SPECIFIC_MEMBERS` | só quem está no conjunto |

Papel: dono e admin editam a família; só o dono apaga; dono e admin gerem convite; admin remove só membro sem cota pendente; dono remove admin ou membro sem cota pendente; ninguém remove o dono; membro não remove. Promover ou rebaixar: só o dono, entre `ADMIN` e `MEMBER`. Dono único não sai. Cota pendente não impede sair (`leaveNeedsWarning` verdadeiro). Só o criador da despesa, e ativo, altera a permissão de registro. Admin que não criou a despesa não altera.

Nome, título, código, dia de vencimento e competência também passam por `FamilyRules` / `CycleRules`, com as mensagens usadas no repositório.

- **Critérios de aceitação:**
  - [ ] A soma das cotas iguais ou por percentual é o total, inclusive com resto.
  - [ ] As transições da tabela estão testadas, e `PAID` não reabre.
  - [ ] Papel e modo de registro estão testados, inclusive o ator que saiu.
  - [ ] Os arquivos não importam Android, Hilt nem Supabase.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.ShareSplitTest" --tests "com.oncheck.app.domain.model.CycleRulesTest" --tests "com.oncheck.app.domain.model.FamilyRulesTest"`.
- **Não fazer:** gerar cota dentro do pagamento (M6.16), tela, repositório.
- **Ponto de verificação:** os três testes passam antes de seguir.

### M6.4 — Implementar repositórios e mappers da Família

- **O que:** exponha operações de família, membro, convite, despesa, ciclo, cota e pagamento, com mapper local/remoto que não perde campo e fakes para a UI futura.
- **Arquivos:** criar `domain/repository/FamilyRepository.kt`, `FamilyInviteRepository.kt`, `SharedExpenseRepository.kt`; implementações em `data/repository/`; DAOs já criados na M6.1; `domain/remote/RemoteFamilyModels.kt`; `data/sync/FamilySyncMapping.kt`; fakes em `app/src/test/java/com/oncheck/app/testing/`; testes do repositório, do mapper e do fake; ligar em `RepositoryModule` e `DatabaseModule`.
- **Como:**
  1. `createFamily` grava a família e o criador como `OWNER` / `ACTIVE` na mesma `withTransaction`. Nome passa por `FamilyRules.normalizeName`.
  2. Escritas marcam `syncStatus = PENDING` e preservam `createdAt`. Exclusão é lógica. Observar esconde `deletedAt`. Família observada por usuário só inclui participação `ACTIVE`. Membros observados incluem quem saiu, desde que a linha não esteja excluída.
  3. `replaceShares` casa por `(cycleId, memberId)`, reativa a linha existente e marca como excluída quem saiu da lista. Em "um paga por todos", a soma tem de ser o total. Em "cada um paga a sua", cada cota tem de ser o valor por pessoa. Lista vazia só limpa.
  4. Mensagens: "Informe o nome da família.", "O nome da família deve ter no máximo 60 caracteres.", "Informe o criador da família.", "Família não encontrada.", "Este usuário já faz parte da família.", "Informe o código do convite.", "O código do convite deve ter só letras e números.", "Já existe um convite com esse código.", "Informe o título da despesa.", "Despesa única não tem dia de vencimento.", "Informe um dia de vencimento entre 1 e 31.", "O valor não pode ser negativo.", "Ciclo não encontrado.", "Despesa não encontrada.", "A soma das cotas deve ser igual ao total.", "Cada cota deve ter o valor definido por pessoa.", "Participante repetido na divisão.", "A cota não pertence ao ciclo.", "Informe um prazo válido." Enum remoto desconhecido lança "Não foi possível ler os dados da família." e não cai num valor padrão.
  5. O mapper converte epoch millis com `formatSyncTimestamp` / `parseSyncTimestamp`. DTO de escrita manda nulo explícito em `deleted_at`, `photo_path`, `due_day`, `accepted_by` e `receipt_photo_path`. `mergeInto` aplica o remoto e marca `SYNCED`.
  6. Fakes ficam em `src/test`, implementam as mesmas interfaces e repetem a validação. Não crie `Fake*` em `src/main`.
- **Critérios de aceitação:**
  - [ ] As operações da seção existem e o criador vira dono na mesma transação.
  - [ ] Mapper de ida e volta conserva os campos, e enum inválido falha com a mensagem acima.
  - [ ] O fake cria família e devolve o dono sem rede.
  - [ ] Validação inválida lança mensagem em português.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`.
- **Não fazer:** tela de criar família (M6.5), encaixar a família em `SyncRepositoryImpl`, chamar `SyncTrigger`.
- **Ponto de verificação:** os três comandos passam.

## 5. Fora do escopo

- Criar, editar e apagar família na tela: `feat/familia/criar-gerenciar`.
- Gerar código, deep link e aceite do convite: `feat/familia/convites`. A leitura do convite por quem não é membro espera um RPC nesse branch.
- Divisão na tela, registrar pagamento gerando cotas e notificação: `feat/familia/despesa-um-paga-por-todos`.
- Bucket do comprovante: `feat/familia/comprovantes-nuvem`.
- Lista de membros autorizados a registrar: `feat/familia/recorrencia` (M6.26).
- Ligar estas tabelas no motor de sync e no `delete_account()` explícito. O cascade de quem criou a família já está decidido; não reescreva a função neste branch.
- Roteiro em `docs/AVALIACAO.md`: nada aqui aparece para o avaliador.

## 6. Pegadinhas

- Policy que faz `select` em `family_members` por dentro da policy de `family_members` entra em recursão. A função tem de ser `security definer` e a tabela não pode ser lida com o RLS do chamador.
- `fallbackToDestructiveMigration` apaga as despesas de quem já usa o app.
- O teste de migration no Windows usa o `MigrationTestHelper` que já está em `MigrationTest`; não troque pelo construtor que compara caminho com `/`.
- Room exporta o schema no `ksp`. A migration que não bate com `10.json` falha em `runMigrationsAndValidate`.
- Não use `Double` nem `BigDecimal` para o centavo persistido. `BigInteger` só na conta do percentual, e o resultado volta a `Long`.
- Não engula enum remoto com `getOrDefault`.
- Não coloque o caminho local do comprovante como se o upload já existisse: o campo é texto e o bucket é outro branch. O mapper não zera o campo, porque sync de família ainda não sobe nada.

## 7. Commits sugeridos

```text
docs(familia): spec do modelo de dados          refs #186 #187 #188 #189
feat(familia): entidades locais e migration     refs #186
feat(familia): schema remoto e RLS              refs #187
feat(familia): regras de divisão e permissão    refs #188
feat(familia): repositórios e mappers           refs #189
```

## 8. Para a pessoa revisar

- As policies em `supabase/migrations/20261218120100_family_rls.sql`: dono, admin, membro e estranho fazem o que a seção 3 descreve, e o schema `private` não está na API.
- A divisão: os primeiros da lista ficam com o centavo extra; o percentual usa resto maior.
- `PAID` não volta atrás.
- Apagar a conta de quem criou uma família apaga essa família por cascade. Vale confirmar se é isso que você quer antes do merge.
- Não há tela neste branch. O que dá para conferir sem emulador são os testes de migration, de regra, de repositório e o pgTAP.
