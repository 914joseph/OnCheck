# Spec — `feat/ia/foto-do-recibo`

| | |
|---|---|
| Fase | M2 · Prioridade P1 · Tamanho M |
| Depende de | `feat/ia/revisao-inteligente` (já na `main`) |
| Épico | IA de recibos |
| Issues | M2.22, M2.23, M2.24 |
| Adequado para | ZCode, com a pessoa no loop. Tem migration e escrita de arquivo; a conferência de que a foto sobrevive a fechar o app é no aparelho. |

## 1. Resultado esperado

Toda despesa criada a partir de uma nota guarda a foto dela. O usuário vê a foto no detalhe da
despesa, e a lista mostra quais despesas vieram de nota e quais foram digitadas à mão.

## 2. Contexto

O nome do app é OnCheck: conferir a nota depois é metade do propósito. Hoje a foto mora no cache e
some. Este branch passa a guardar a foto no armazenamento privado do app e a vincular à despesa.
Também é pré-requisito do modo "cada um paga a sua" da família, em que cada membro anexa o
comprovante.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ReceiptImageCache.kt`: onde a foto fica
   antes de ser guardada.
2. `app/src/main/java/com/oncheck/app/data/local/ExpenseEntity.kt`, `ExpenseDao.kt`,
   `AppDatabase.kt` e `di/DatabaseModule.kt`: a versão 4 do banco e a última migration.
3. `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt`: o padrão dos testes de
   migration.
4. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseViewModel.kt` e
   `ExpenseFormState`: o salvamento.
5. `app/src/main/java/com/oncheck/app/ui/screens/detail/ExpenseDetailScreen.kt` e
   `ui/screens/home/HomeScreen.kt`: onde a foto e o indicador aparecem.
6. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt`: `decodeSampledBitmap`,
   que limita a imagem a 2048 pixels.

**Estado atual:** o banco está na versão 4. A entidade não tem coluna para foto nem para a origem
da despesa. A foto fica em `cacheDir` com nome `receipt-<timestamp>.jpg`.

## 3. Decisões já tomadas

- A foto vai em `filesDir/receipts/<id da despesa>.jpg`, comprimida e com o lado maior limitado a
  1600 pixels. Nunca dentro do Room.
- Duas colunas novas: `receiptPhotoPath`, texto opcional, e `source`, com `SCANNED` ou `MANUAL`.
- Falha ao guardar a foto não pode perder a despesa.
- Exclusão é lógica, e a foto fica. A limpeza definitiva entra com a sincronização.

## 4. Tarefas

### M2.22 — Guardar a foto e a origem da despesa

- **O que:** criar o armazenador de fotos, as colunas novas com migration, e ligar tudo ao
  salvamento.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/data/local/ReceiptPhotoStore.kt`,
  `app/src/main/java/com/oncheck/app/domain/model/ExpenseSource.kt`,
  `app/schemas/com.oncheck.app.AppDatabase/5.json`; alterar `domain/model/Expense.kt`,
  `domain/repository/ExpenseRepository.kt`, `data/local/ExpenseEntity.kt`, `ExpenseDao.kt`,
  `AppDatabase.kt`, `di/DatabaseModule.kt`, `data/repository/ExpenseRepositoryImpl.kt`,
  `ui/screens/review/ExpenseFormState` (no arquivo de `ExpenseForm.kt`),
  `ReviewExpenseViewModel.kt`, `ui/screens/scanner/ScannerViewModel.kt`,
  `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt`.
- **Como:**
  1. A origem, no domínio:

     ```kotlin
     enum class ExpenseSource { SCANNED, MANUAL }
     ```

     `Expense` ganha `val receiptPhotoPath: String? = null` e
     `val source: ExpenseSource = ExpenseSource.MANUAL`.
  2. O armazenador:

     ```kotlin
     class ReceiptPhotoStore @Inject constructor(
         @ApplicationContext private val context: Context,
     ) {
         /** Copia a foto para filesDir/receipts/<expenseId>.jpg, limitada e comprimida. Devolve o caminho. */
         suspend fun save(sourcePath: String, expenseId: String): String

         fun delete(expenseId: String)

         /** Apaga do cache as fotos de escaneamento com mais de um dia. */
         suspend fun clearStaleCache(now: Long = System.currentTimeMillis())
     }
     ```

     Em `save`, decodifique com `inSampleSize` até o lado maior caber em 1600 pixels e grave JPEG
     com qualidade 85, tudo em `Dispatchers.IO`.
  3. A entidade ganha `val receiptPhotoPath: String? = null` e
     `@ColumnInfo(defaultValue = "MANUAL") val source: ExpenseSource = ExpenseSource.MANUAL`.
  4. `version = 5` e a migration, registrada em `DatabaseModule`:

     ```kotlin
     val MIGRATION_4_5 = object : Migration(4, 5) {
         override fun migrate(db: SupportSQLiteDatabase) {
             db.execSQL("ALTER TABLE expenses ADD COLUMN receiptPhotoPath TEXT")
             db.execSQL("ALTER TABLE expenses ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'")
         }
     }
     ```

     Rode `./gradlew :app:kspDebugKotlin` para gerar `5.json`.
  5. No DAO, `suspend fun updatePhotoPath(id: String, path: String, at: Long)`, com
     `UPDATE ... SET receiptPhotoPath = :path, updatedAt = :at`. No repositório,
     `suspend fun updateReceiptPhoto(id: String, path: String)`. `updateExpense` passa a copiar
     `receiptPhotoPath` e `source` também.
  6. `ExpenseFormState` ganha `val receiptImagePath: String? = null`, preenchido em
     `initialize` a partir do recibo. Ao salvar, `source` é `SCANNED` quando o estado veio de um
     recibo e `MANUAL` no contrário.
  7. Depois de `repository.saveExpense`, se houver `receiptImagePath`:
     `runCatching { photoStore.save(path, expense.id) }` e, em sucesso,
     `repository.updateReceiptPhoto(expense.id, savedPath)`. Se falhar, a despesa já está salva:
     registre em log e siga.
  8. Em `ScannerViewModel`, ao ser criado, chame `photoStore.clearStaleCache()` em
     `Dispatchers.IO`.
  9. Em `MigrationTest`: `migrate 4 para 5 preserva as despesas`. Depois de
     `runMigrationsAndValidate(5, AppDatabase.MIGRATION_4_5)`, confira `receiptPhotoPath` nulo e
     `source` igual a `MANUAL`.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:testDebugUnitTest :app:assembleDebug` passam, e `5.json` está commitado.
  - [ ] Uma despesa escaneada cria `files/receipts/<id>.jpg`.
  - [ ] Se o armazenador lançar exceção, a despesa aparece na lista mesmo assim.
  - [ ] Despesa digitada à mão tem `source = MANUAL` e nenhuma foto.
- **Verificação:** os dois comandos. No aparelho: escanear, salvar, fechar o app, abrir de novo e
  procurar o arquivo com o Device Explorer do Android Studio.
- **Não fazer:** gravar a foto como BLOB no Room. Apagar a foto na exclusão lógica.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M2.23 — Foto no detalhe da despesa

- **O que:** mostrar a foto no detalhe, em miniatura e em tela cheia.
- **Arquivos:** alterar `ui/screens/detail/ExpenseDetailScreen.kt`, `res/values/strings.xml`.
- **Como:** se `expense.receiptPhotoPath` não for nulo, mostre a foto no topo do detalhe, com a
  largura cheia e cantos arredondados. Ao tocar, abre um `Dialog` com a imagem em tela cheia
  (`ContentScale.Fit`), que fecha ao tocar. Carregue com `AsyncImage` do Coil, passando `File(path)`.
- **Critérios de aceitação:**
  - [ ] A foto aparece para despesa escaneada e não aparece para a digitada à mão.
  - [ ] A foto chega na orientação certa.
  - [ ] Nenhum texto literal dentro de composable.
- **Verificação:** `./gradlew :app:assembleDebug`. No aparelho: abrir o detalhe das duas
  despesas.
- **Não fazer:** zoom por pinça: fica para o polimento.

### M2.24 — Indicador de origem na lista

- **O que:** mostrar na lista quais despesas vieram de nota.
- **Arquivos:** alterar `ui/screens/home/HomeScreen.kt`, `res/values/strings.xml`.
- **Como:** em `ExpenseRow`, um ícone à esquerda: `Icons.AutoMirrored.Filled.ReceiptLong` para
  `SCANNED` e `Icons.Default.Edit` para `MANUAL`, com `contentDescription` distinto para cada
  (recursos `expense_source_scanned` e `expense_source_manual`).
- **Critérios de aceitação:**
  - [ ] Os dois tipos de despesa aparecem com ícones diferentes.
  - [ ] Os ícones não quebram o alinhamento com textos longos.
- **Verificação:** `./gradlew :app:assembleDebug`. No aparelho: a lista com um de cada tipo.
- **Não fazer:** por texto além do ícone.

## 5. Fora do escopo

- Apagar a foto junto com a limpeza definitiva de despesas excluídas: entra com
  `feat/contas/sincronizacao`.
- Foto na nuvem: `feat/familia/comprovantes-nuvem`.
- Zoom: `feat/empty-states-polimento`.

## 6. Pegadinhas

- `filesDir` sobrevive a fechar o app, e `cacheDir` pode ser limpo pelo sistema a qualquer hora.
  Trocar um pelo outro perde fotos.
- `@ColumnInfo(defaultValue = "MANUAL")` precisa estar na entidade, igual ao `DEFAULT` da
  migration, senão a validação da migration reclama.
- `ReceiptPhotoStore.save` não pode rodar na main thread: decode e escrita de arquivo são
  bloqueantes.
- Rodar `kspDebugKotlin` depois de mudar a entidade, antes do teste de migration.

## 7. Commits sugeridos

```text
feat(data): foto do recibo e origem da despesa com migration
feat(ui): foto da nota no detalhe da despesa
feat(ui): indicador de origem na lista
```

## 8. Para a pessoa revisar

- Escanear e salvar; fechar o app; abrir de novo; abrir o detalhe. A foto está lá.
- Cadastrar à mão e ver o ícone diferente na lista.
- No Device Explorer, a pasta `files/receipts` tem um arquivo por despesa escaneada.
