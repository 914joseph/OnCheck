# Spec — `feat/contas/lixeira-despesas`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho M |
| Depende de | `feat/contas/sincronizacao` e `feat/editar-excluir-despesa` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.33 (#89) |
| Adequado para | ZCode com a pessoa no loop. A exclusão permanente não pode ressuscitar despesa. |

## 1. Resultado esperado

A aba Despesas abre a lixeira das despesas excluídas, com data e prazo de 30 dias. Dá para
selecionar várias e apagá-las de vez, com confirmação. O que passa de 30 dias sai sozinho. A
exclusão permanente chega aos outros aparelhos e não volta depois de sincronizar de novo.

## 2. Contexto

O roadmap (`feat/contas/lixeira-despesas`, M4.33) pede a lixeira sincronizada. A exclusão de hoje
só preenche `deletedAt` e a linha continua no Room e no Supabase, de propósito: o pull incremental
não enxerga linha que sumiu, e um aparelho que ainda tem a cópia a reenviaria.

**Leia antes de começar** (nesta ordem):

1. `data/repository/SyncRepositoryImpl.kt`: pull, push e a regra de `updatedAt`.
2. `data/local/ExpenseDao.kt` e `ExpenseEntity.kt`: exclusão lógica e o que a lista enxerga.
3. `data/sync/ExpenseSyncMapping.kt` e `domain/remote/RemoteSyncModels.kt`: o que sobe no upsert.
4. `ui/screens/home/HomeScreen.kt`: multiescolha, diálogo e o botão Histórico.
5. `supabase/migrations/20261209120200_keys_indexes_updated_at.sql`: o trigger de `updated_at`.
6. `docs/specs/M4/feat-contas-sincronizacao.md`: o que este branch não pode desfazer.

**Estado atual:** a Home lista só `deletedAt` nulo. "Desfazer" limpa `deletedAt`. Não há tela de
lixeira, prazo nem exclusão física. O sync trata `deleted_at` como tombstone e mantém a linha.

## 3. Decisões já tomadas

- A lixeira não restaura. "Desfazer" continua só no aviso da exclusão lógica.
- Trinta dias são 30 × 24 horas a partir de `deletedAt`. No instante exato, já vence.
- A exclusão permanente de despesa que já tem `ownerId` grava `purgedAt` e só apaga a linha local
  depois que o upsert devolve `purged_at`. Sem dono, apaga na hora: o servidor nunca teve a linha.
- `purgedAt` é pegajoso. Um pull ou um upsert mais novo não limpa `purged_at` nem devolve a
  despesa à lista. O trigger no Postgres segura a coluna; o cliente também não aplica conteúdo
  remoto por cima de um purge local ainda pendente.
- A linha some da lixeira assim que `purgedAt` é preenchido. Se o envio falha, ela continua no
  Room como pendente e o indicador de sync mostra pendência ou erro. Não volta para a lista viva.
- Texto novo vem de `strings.xml`. O relógio da retenção é função pura no `domain`.

## 4. Tarefas

### M4.33 — Lixeira sincronizada

- **O que:** listar despesas excluídas, apagar de vez com confirmação, vencer aos 30 dias e
  propagar essa exclusão sem ressuscitar a linha.
- **Arquivos:** criar `domain/model/TrashRetention.kt`, `domain/model/TrashedExpense.kt`,
  `ui/screens/trash/TrashScreen.kt`, `ui/screens/trash/TrashViewModel.kt` e a migration
  `supabase/migrations/20261216190000_expense_purged_at.sql`. Alterar `Expense`, não: alterar
  `ExpenseEntity`, `ExpenseDao`, `AppDatabase`, `DatabaseModule`, `ExpenseRepository`,
  `ExpenseRepositoryImpl`, `RemoteExpense`, `RemoteExpenseWrite`, `ExpenseSyncMapping`,
  `SyncRepositoryImpl`, `FakeRemoteDataSource`, `HomeScreen`, `HomeViewModel`, `Routes`,
  `NavGraph`, `strings.xml`, `docs/AVALIACAO.md` e os fakes de repositório dos testes.
- **Como:**
  1. Coluna local `purgedAt` (nullable, no fim da entidade). `version` 8, `MIGRATION_7_8`,
     registro no módulo e schema exportado. Coluna remota `purged_at timestamptz`, aditiva.
     Trigger `BEFORE UPDATE` que, se `old.purged_at` não for nulo, mantém `purged_at` e não deixa
     `deleted_at` voltar a nulo. O trigger de `updated_at` continua carimbando `now()`.
  2. `TrashRetention`: `isExpired(deletedAt, now)` e `remainingWholeDays`, arredondado para cima.
     A lixeira observa
     `deletedAt IS NOT NULL AND purgedAt IS NULL`, mais recentes primeiro.
  3. `purgeExpenses`: sem dono, apaga itens, linha e arquivo da foto. Com dono, só preenche
     `purgedAt`, `updatedAt` e `PENDING`, e agenda sync. Id vivo, desconhecido ou já purgado é
     ignorado. `purgeExpired` usa o mesmo caminho para `deletedAt <= now - 30 dias`.
  4. `restore` não mexe em linha com `purgedAt`.
  5. No começo do `syncNow`, `purgeExpired` sem agendar outro trabalho. No pull: `purged_at`
     remoto descarta a linha local (e não insere se ela não existe); purge local pendente não
     aceita conteúdo remoto sem `purged_at`. No push: se a resposta não ecoa `purged_at`, a linha
     fica `PENDING`; se ecoa, aí sim apaga linha, itens e foto.
  6. Aba Despesas: ação "Lixeira" ao lado de "Histórico". Tela com voltar, data de exclusão, prazo
     ("N dias restantes" ou "menos de 1 dia restante"), toque longo para multiescolha, botão
     "Excluir permanentemente" só com seleção e `AlertDialog`. Cancelar não grava. Confirmar chama
     o purge. Abrir a Home ou a lixeira roda `purgeExpired`.
- **Critérios de aceitação:**
  - [ ] A lixeira mostra só despesas excluídas, com data de exclusão e prazo restante.
  - [ ] Dá para selecionar várias e usar Excluir permanentemente.
  - [ ] A confirmação identifica a exclusão permanente; cancelar não altera dados; confirmar apaga
    as selecionadas.
  - [ ] Despesa com 30 dias desde `deletedAt` é removida de vez.
  - [ ] A exclusão permanente sincroniza e não reaparece depois de um pull completo.
  - [ ] Offline ou resposta sem `purged_at` não apaga a linha local nem a devolve à lista viva.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No emulador: lixeira vazia, item com prazo, cancelar, confirmar, e o
  item some da lixeira e da lista.
- **Não fazer:** botão de restaurar na lixeira, subir foto ou itens, apagar a linha no Postgres
  (o tombstone precisa continuar lá).
- **Ponto de verificação:** os testes de repositório, de retenção e de sync passam antes de seguir
  para a tela. A tela só entra depois disso.

## 5. Fora do escopo

- Restaurar pela lixeira (a issue deixa de fora). O "Desfazer" da exclusão lógica permanece.
- Itens da nota e foto do recibo continuam só no aparelho; a exclusão permanente apaga a cópia
  local, sem inventar upload.
- Sair da conta no meio de um purge ainda não enviado: `keepLocalData` já apaga despesas de conta
  com `deletedAt`. Não muda neste branch.

## 6. Pegadinhas

- `DELETE` remoto não aparece no pull por `updated_at`. Sem `purged_at`, o outro aparelho reenvia
  a linha.
- Apagar a linha local antes do upsert confirmado faz o próximo pull reinserir o `deleted_at`.
- O trigger `set_updated_at` ignora o horário do cliente. Vale o `purged_at` devolvido.
- Upsert de um app antigo não manda `purged_at`. O trigger no `UPDATE` impede limpar a coluna.
- `purgedAt` tem de ser a última coluna da entidade. `ADD COLUMN` põe a coluna no fim; no meio, o
  schema exportado não bate com a migration.
- `WorkManager` no teste Robolectric continua fora. O purge entra no `syncNow` e na abertura da
  Home, sem worker novo.

## 7. Commits sugeridos

```text
docs(trash): spec da lixeira de despesas          refs #89
feat(trash): retenção de 30 dias e purge local    refs #89
feat(trash): sincronizar exclusão permanente      refs #89
feat(trash): tela da lixeira na aba Despesas      refs #89
docs(avaliacao): caso da lixeira de despesas      refs #89
```

## 8. Para a pessoa revisar

- Aba Despesas, "Lixeira": vazia no começo; depois de excluir uma despesa, ela aparece com a data
  e os dias. Cancelar o diálogo não tira o item. Confirmar tira.
- Logado, modo avião, excluir permanentemente: o item sai da lixeira, a Home não o mostra de
  volta, e o indicador fica pendente ou em erro. Com rede, sincroniza e um pull seguinte não
  traz a despesa.
- Despesa excluída há mais de 30 dias some ao abrir o app, sem passar pelo diálogo.
