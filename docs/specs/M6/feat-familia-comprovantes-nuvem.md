# Spec — `feat/familia/comprovantes-nuvem`

| | |
|---|---|
| Fase | M6 · Prioridade P1 · Tamanho M |
| Depende de | `feat/familia/despesa-um-paga-por-todos` (já na `main`) |
| Épico | Família |
| Issues | M6.18 (#198) |
| Adequado para | ZCode com a pessoa no loop. Bucket privado, URL assinada e a migration no projeto de avaliação pedem conferência. |

## 1. Resultado esperado

O comprovante do pagamento sobe para um bucket privado do Supabase Storage. O banco guarda só o caminho do objeto. A miniatura aparece no detalhe, o toque abre o original por URL assinada de curta duração, a outra conta da família também abre, falha de upload não desfaz o pagamento e excluir a despesa remove o arquivo.

## 2. Contexto

A M6.16 copia o comprovante para `filesDir/payments/<paymentId>.jpg` e grava esse caminho local em `receiptPhotoPath`. O detalhe mostra o arquivo deste aparelho. A família ainda não entra no motor de sync: duas contas no mesmo aparelho compartilham o Room. Sem publicar família e membros no Postgres, a policy do Storage não reconhece o outro membro.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: bloco `feat/familia/comprovantes-nuvem`.
2. `docs/specs/M6/feat-familia-despesa-um-paga-por-todos.md`: comprovante local e pagamento.
3. `docs/specs/M4/feat-contas-perfil.md`: bucket privado `avatars`, caminho novo, sem policy de `update`.
4. `domain/remote/RemoteStorageDataSource.kt`, `data/remote/SupabaseStorageDataSource.kt` e `supabase/migrations/20261214120000_avatars_bucket.sql`.
5. `domain/repository/PaymentReceiptStore.kt`, `data/local/PaymentReceiptStoreImpl.kt`, `ui/screens/family/expense/FamilyExpensePayViewModel.kt` e `FamilyExpenseDetailScreen.kt`.
6. `supabase/migrations/20261218120100_family_rls.sql`: `private.is_family_member`.

**Estado atual:** o pagamento grava o caminho local. Não há bucket `receipts`, URL assinada nem exclusão da despesa compartilhada na tela. `RemoteStorageDataSource` faz upload, download autenticado, lista e apaga. Família e membros ficam só no Room.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Bucket privado `receipts`.** JPEG, até 2 MB. Objeto `<familyId>/<paymentId>.jpg`. Sem policy de `update`: o caminho é estável por pagamento. `anon` não lê. Estranho à família não lê.
- **O banco guarda o caminho, nunca a URL assinada.** Depois do upload, `receiptPhotoPath` passa a ser `<familyId>/<paymentId>.jpg`. A URL assinada vale 5 minutos e nasce na hora de mostrar ou abrir. Não grave URL no Room nem no Postgres.
- **Miniatura local.** O JPEG comprimido continua em `filesDir/payments/<paymentId>.jpg`. A miniatura prefere o arquivo local. Sem arquivo, baixa pela URL assinada e grava a miniatura local. O toque abre o original em tela cheia, pela mesma fonte.
- **Pagamento antes do upload.** Grave o pagamento com o caminho local. Só então publique família e membros no remoto (o mínimo para o RLS do Storage) e envie o arquivo. Falha de rede, de policy ou de bucket mantém o pagamento e a miniatura local. Abrir o detalhe tenta o upload de novo se o caminho ainda for local.
- **Publicar família e membros.** Sem essas linhas no Postgres, `is_family_member` falha. O criador envia a família, a própria linha de dono e os demais membros ativos. Isso não liga o motor de sync da família nem sobe despesa, ciclo, cota ou pagamento.
- **Excluir a despesa.** Criador, dono ou admin vê **Excluir** no detalhe, com confirmação. A exclusão é lógica. Em seguida apaga miniaturas locais e objetos remotos dos pagamentos daquela despesa. Falha ao apagar o objeto remoto não devolve a despesa.
- **Repositório local da despesa não chama o Storage.** `PaymentReceiptStore` continua só em disco. Upload, URL assinada e limpeza remota ficam em `PaymentReceiptRepository`.
- **Sem migration do Room.** O campo `receiptPhotoPath` já é texto.

## 4. Tarefas

### M6.18 — Guardar comprovantes no Supabase Storage

- **O que:** envie o comprovante ao bucket privado, mostre a miniatura, abra o original por URL assinada e apague o arquivo ao excluir a despesa.
- **Arquivos:** criar `docs/specs/M6/feat-familia-comprovantes-nuvem.md`, `domain/model/PaymentReceipt.kt`, `domain/repository/PaymentReceiptRepository.kt`, `data/repository/PaymentReceiptRepositoryImpl.kt`, `supabase/migrations/20261220120000_receipts_bucket.sql`, `supabase/tests/receipts_bucket_test.sql`; alterar `RemoteStorageDataSource`, `SupabaseStorageDataSource`, `RemoteDataSource`, `SupabasePostgrestDataSource`, `PaymentReceiptStore`, `PaymentReceiptStoreImpl`, DAOs de ciclo e membro, `FamilyRules`, telas de pagamento e detalhe, `strings.xml`, `DatabaseModule`, fakes, `supabase/README.md` e `docs/AVALIACAO.md`.
- **Como:**
  1. A migration cria o bucket e as policies de `select`, `insert` e `delete` para membro ativo da família da pasta. Sem `update`. Sem bucket público.
  2. `createSignedUrl(bucket, path, expiresInSeconds)` entra na interface de Storage. O SDK fica em `data/remote`.
  3. Confirmar o pagamento copia o comprovante, grava o pagamento e tenta o upload. Sucesso atualiza `receiptPhotoPath` para o caminho remoto. Falha não apaga o pagamento.
  4. O detalhe mostra a miniatura. Toque abre o original. Sem arquivo local, usa a URL assinada.
  5. **Excluir** pede confirmação, marca a despesa e remove os arquivos.
- **Critérios de aceitação:**
  - [x] O upload usa bucket privado e retorna caminho/URL assinada.
  - [x] A miniatura é exibida e o original abre.
  - [x] Excluir a despesa remove o arquivo.
  - [x] Falha de upload não perde o pagamento.
- **Verificação:** testes de `PaymentReceipt`, `PaymentReceiptRepositoryImpl` e pgTAP do bucket. `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador, com duas contas: enviar o comprovante, abrir a miniatura e o original; na segunda conta, abrir o mesmo comprovante. Aplicar a migration no projeto de avaliação antes do upload real.
- **Não fazer:** cada um paga a sua (M6.19), sync completo da família, tornar o bucket público, gravar URL assinada permanente.
- **Ponto de verificação:** os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| caminho | família `f`, pagamento `p` | `f/p.jpg` |
| URL no banco | `https://…/sign/…` | recusado; só caminho de objeto ou arquivo local |
| upload ok | JPEG local | `receiptPhotoPath` = caminho remoto; objeto no bucket |
| upload falha | rede fora | pagamento gravado; caminho local permanece |
| estranho | outra família | policy recusa leitura |
| excluir | despesa com comprovante | objeto e miniatura somem |

## 5. Fora do escopo

- Cada um paga a sua: `feat/familia/despesa-cada-um-registra`.
- Motor de sync da família, push e recorrência.
- Foto da família no bucket. Continua só no aparelho.
- Comprovante da despesa pessoal.

## 6. Pegadinhas

- A família ainda não sincroniza. Sem publicar família e membros, o upload ou a leitura da outra conta falha com permissão.
- O upsert do PostgREST faz `RETURNING` e `ON CONFLICT`. O criador precisa ler e atualizar a família antes da linha de dono, ler a própria linha de membro e republicar essa linha; senão a publicação cai em RLS e o comprovante fica só no aparelho.
- O membro comum não insere a família nem os outros membros. O criador publica; o upload do membro só funciona depois disso.
- `ArchitectureTest` proíbe nuvem em `data/local`. Não injete `RemoteStorageDataSource` em `PaymentReceiptStoreImpl`.
- `createSignedUrl` no SDK 3.9.0 recebe `Duration`, não `Int`.
- Coil não manda o token da sessão. Bucket privado abre com URL assinada ou com arquivo local, não com a URL autenticada crua.
- Não use `fallbackToDestructiveMigration`. Não torne o bucket público para “facilitar” o Coil.
- A migration precisa estar no projeto de avaliação. Sem ela, o pagamento local continua e o upload falha.

## 7. Commits sugeridos

```text
docs(familia): spec dos comprovantes na nuvem          refs #198
feat(familia): bucket privado e URL assinada           refs #198
feat(familia): enviar comprovante e abrir o original   refs #198
feat(familia): apagar comprovante ao excluir despesa   refs #198
```

## 8. Para a pessoa revisar

- Pagamento com foto: detalhe mostra a miniatura; o toque abre o original.
- Segunda conta no mesmo aparelho, **Sair e manter os dados**: o comprovante abre.
- Modo avião no pagamento com foto: o pagamento fica gravado e a miniatura local aparece.
- Excluir a despesa: some da lista; o arquivo não reabre.
- No Storage, o bucket `receipts` está privado e o objeto é `<familyId>/<paymentId>.jpg`.
- Aplicar as migrations `20261220120000` a `20261220160000` no projeto de avaliação.
