# Spec — `refactor/modelo-de-dados-sync`

| | |
|---|---|
| Fase | M0 · Prioridade P0 · Tamanho G |
| Depende de | `feat/categorias-personalizadas` (já na `main`) |
| Épico | — |
| Issues | M0.18, M0.19, M0.20, M0.21 |
| Adequado para | ZCode, com a pessoa no loop. Toca migrations do Room e todo lugar que lida com dinheiro. As regras estão dadas; o que exige a pessoa é rodar no aparelho e decidir se algo der errado na migration. |

## 1. Resultado esperado

Depois deste branch, cada despesa tem um id que não colide entre aparelhos, o valor é guardado
em centavos, a tabela tem as colunas de que a sincronização vai precisar, e toda migration está
coberta por teste.

## 2. Contexto

A sincronização do épico de contas precisa de três coisas que o modelo atual não tem. Um id
gerado por autoincremento colide entre dois aparelhos. `Double` perde precisão e viaja mal em
JSON. E não há como saber quem é o dono da linha, quando ela mudou ou se foi excluída. Trocar
isso depois de outros features construídas em cima fica muito mais caro, por isso vem agora.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/data/local/ExpenseEntity.kt`, `ExpenseDao.kt` e
   `AppDatabase.kt`: a entidade, o DAO e as migrations de hoje.
2. `app/src/main/java/com/oncheck/app/di/DatabaseModule.kt`: onde as migrations são registradas.
3. `app/src/main/java/com/oncheck/app/domain/model/Expense.kt` e `ExtractedReceiptData.kt`.
4. `app/src/main/java/com/oncheck/app/data/repository/ExpenseRepositoryImpl.kt`.
5. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeViewModel.kt` e `HomeScreen.kt`: a soma
   do mês e o `formatCurrency` privado.
6. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseViewModel.kt`: onde o valor é
   lido do formulário.
7. `app/src/main/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzer.kt`: onde o valor vindo da
   IA é lido.
8. `app/src/test/java/com/oncheck/app/domain/model/ExpenseCategoryTest.kt`: estilo de teste.

**Estado atual:** `Expense.id` é `Long` com `autoGenerate`; `amount` é `Double`; `AppDatabase` está
na versão 2 com `exportSchema = false`; não existe `app/schemas/`; a tela formata com
`NumberFormat` próprio; o formulário converte com `replace(',', '.').toDoubleOrNull()`; o analyzer
lê `json.getDouble("amount")`.

## 3. Decisões já tomadas

- Id: `String` no formato UUID, gerado no código antes de inserir.
- Dinheiro: `Long` em centavos, campo chamado `amountCents`, em todas as camadas, inclusive em
  `ExtractedReceiptData`.
- Entrada do usuário aceita vírgula decimal. Um ponto sem vírgula é tratado como separador
  decimal.
- Colunas de sincronização: `ownerId`, `createdAt`, `updatedAt`, `deletedAt`, `syncStatus`.
- `SyncStatus` tem três valores. `LOCAL`: dado do modo visitante, nunca enviado. `PENDING`:
  alterado, esperando envio. `SYNCED`: igual ao remoto. Neste branch toda escrita usa `LOCAL`.
- Schemas ficam versionados em `app/schemas/com.oncheck.app.data.local.AppDatabase/<versão>.json`:
  o compilador do Room nomeia a pasta pelo nome qualificado da classe `AppDatabase`.
- Testes de migration rodam com Robolectric, dentro de `testDebugUnitTest`, para rodarem no CI
  sem emulador.
- As colunas de sincronização são detalhe de persistência. O `Expense` do domínio não as expõe
  neste branch.

## 4. Tarefas

Cada tarefa deixa o app compilando e testando. Faça na ordem.

### M0.18 — `MoneyFormatter`

- **O que:** criar o conversor único de dinheiro, com testes. Nenhuma entidade muda aqui.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/model/MoneyFormatter.kt` e
  `app/src/test/java/com/oncheck/app/domain/model/MoneyFormatterTest.kt`.
- **Como:**

  ```kotlin
  object MoneyFormatter {
      /** 123456 -> "R$ 1.234,56" */
      fun format(amountCents: Long): String

      /** 123456 -> "1.234,56", sem símbolo, para os campos do formulário. */
      fun formatPlain(amountCents: Long): String

      /** Entrada do usuário. Null se vazia, inválida ou negativa. */
      fun parseToCents(input: String): Long?

      /** Número que chegou como texto: "45.90", "45,90", "R$ 45,90". Null se não reconhecer. */
      fun centsFromText(text: String): Long?

      /** Número que chegou como Double. Lança IllegalArgumentException se não for finito. */
      fun centsFrom(value: Double): Long
  }
  ```

  Regras de `parseToCents` e de `centsFromText`:

  1. Remova `R$`, espaços e o espaço inseparável (`\u00A0`).
  2. Com vírgula: a vírgula é o separador decimal e os pontos são de milhar. `"1.234,56"` vira
     `123456`.
  3. Sem vírgula e com ponto: o ponto é o separador decimal. `"12.34"` vira `1234`.
  4. Sem vírgula e sem ponto: reais inteiros. `"12"` vira `1200`.
  5. Mais de duas casas decimais: arredonde para cima na metade. `"12.345"` vira `1235`.
  6. Vazio, sinal negativo ou caractere que não seja dígito, ponto, vírgula, `R` ou `$`: `null`.

  Use `BigDecimal`. Nunca `Double` dentro da conversão.

  Casos de teste:

  | Entrada | Função | Saída |
  |---|---|---|
  | `123456` | `format` | `"R$ 1.234,56"` |
  | `5` | `format` | `"R$ 0,05"` |
  | `0` | `format` | `"R$ 0,00"` |
  | `123456` | `formatPlain` | `"1.234,56"` |
  | `"12,34"` | `parseToCents` | `1234` |
  | `"12.34"` | `parseToCents` | `1234` |
  | `"1.234,56"` | `parseToCents` | `123456` |
  | `"R$ 12,34"` | `parseToCents` | `1234` |
  | `"12"` | `parseToCents` | `1200` |
  | `""` | `parseToCents` | `null` |
  | `"-5"` | `parseToCents` | `null` |
  | `"abc"` | `parseToCents` | `null` |
  | `"45,90"` | `centsFromText` | `4590` |
  | `"R$ 1.234,56"` | `centsFromText` | `123456` |
  | `12.34` | `centsFrom(Double)` | `1234` |
  | `12.345` | `centsFrom(Double)` | `1235` |
  | `Double.NaN` | `centsFrom(Double)` | `IllegalArgumentException` |

- **Critérios de aceitação:**
  - [ ] Os casos da tabela estão em `MoneyFormatterTest` e passam.
  - [ ] Nenhum outro arquivo do projeto muda nesta tarefa.
- **Verificação:**
  `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.MoneyFormatterTest"`.
- **Não fazer:** usar o `Locale` padrão do aparelho. A moeda é sempre a de pt-BR.
- **Ponto de verificação:** rode o teste antes de seguir.

### M0.19 — Exportar schemas e testar a migration 1 → 2

- **O que:** ligar a exportação de schema do Room, guardar os schemas das versões 1 e 2 e criar
  o teste de migration.
- **Arquivos:** alterar `data/local/AppDatabase.kt` e `app/build.gradle.kts`; criar
  `app/schemas/com.oncheck.app.data.local.AppDatabase/1.json` e `2.json`; criar
  `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt`.
- **Como:**
  1. Em `AppDatabase`, troque `exportSchema = false` por `exportSchema = true`.
  2. Em `app/build.gradle.kts`, diga ao KSP onde guardar o schema. A outra forma é o plugin
     Gradle do Room; use uma das duas e anote qual no PR.

     ```kotlin
     ksp { arg("room.schemaLocation", "$projectDir/schemas") }
     ```

  3. Rode `./gradlew :app:kspDebugKotlin`. Nasce
     `app/schemas/com.oncheck.app.data.local.AppDatabase/2.json`, porque a versão atual é 2.
     A pasta leva o nome qualificado da classe `AppDatabase`: é o compilador do Room que a
     escolhe, e é esse caminho que o `MigrationTestHelper` procura.
  4. O schema da versão 1 nunca foi exportado. Gere-o a partir do commit `b951a93`, numa árvore
     separada. Nessa pasta, repita os passos 1 e 2, rode `./gradlew :app:kspDebugKotlin` e copie
     o `1.json` de lá para este repositório.

     ```shell
     git worktree add ../oncheck-v1 b951a93
     ```

     Depois: `git worktree remove --force ../oncheck-v1`, porque a árvore fica com alterações.

     Dois ajustes só nessa árvore, que é descartável. Ela não tem `local.properties`, então
     exporte `ANDROID_HOME` antes de rodar. E `b951a93` declara `compileSdk = 36`, com o qual as
     dependências atuais não compilam: troque o `compileSdk` por 37 lá. O schema não depende de
     nenhum dos dois.

  5. Dependências de teste, em `app/build.gradle.kts`: `androidx.room:room-testing` na mesma
     versão do Room, `org.robolectric:robolectric`, `androidx.test:core` e
     `androidx.test.ext:junit`, todas como `testImplementation`. E:

     ```kotlin
     android {
         testOptions { unitTests { isIncludeAndroidResources = true } }
         sourceSets { getByName("debug").assets.srcDir("$projectDir/schemas") }
     }
     ```

     Os schemas entram pelos assets de `debug` porque o AGP 9.5 não empacota assets do source set
     de teste unitário: o Robolectric só enxerga os assets do app. O efeito é os JSON irem no APK
     de debug; no de release, não.

  6. Escreva `MigrationTest` com `@RunWith(AndroidJUnit4::class)` e `MigrationTestHelper`. Dois
     testes:
     - `migrate 1 para 2 cria e semeia a tabela de categorias`: crie o banco na versão 1, insira
       uma despesa com `category = 'LAZER'`, rode a migration `1 → 2` com validação e confira
       seis linhas em `categories` e a despesa intacta.
     - `banco novo na versao 2 ja tem as categorias padrao`: abra pelo Room, com o callback, e
       confira as seis linhas.

  Do `MigrationTestHelper`, use o construtor que recebe um `SQLiteDriver`: `Instrumentation`, o
  arquivo do banco, `AndroidSQLiteDriver()` e `AppDatabase::class`. O construtor padrão compara o
  caminho do banco usando `/` e falha em teste JVM no Windows. Com esse construtor,
  `createDatabase(version)` e `runMigrationsAndValidate(version, migrations)` devolvem uma
  `SQLiteConnection`; leia os resultados com `prepare(...)`, `step()` e os getters.

  Os construtores de `MigrationTestHelper` mudam entre versões do Room. Confira no código-fonte
  em `~/.gradle/caches/modules-2/files-2.1/androidx.room/`.
- **Critérios de aceitação:**
  - [ ] `app/schemas/` tem `1.json` e `2.json` commitados.
  - [ ] `./gradlew :app:testDebugUnitTest` roda `MigrationTest` e passa.
  - [ ] Nenhuma entidade muda nesta tarefa.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.data.local.MigrationTest"`.
  A primeira execução baixa o Robolectric e demora.
- **Não fazer:** escrever os JSON à mão. Eles saem do compilador do Room.
- **Ponto de verificação:** rode `MigrationTest` antes de seguir.

### M0.20 — Ids UUID e dinheiro em centavos

- **O que:** trocar o tipo do id e do valor em todas as camadas, com migration 2 → 3.
- **Arquivos:** alterar `domain/model/Expense.kt`, `domain/model/ExtractedReceiptData.kt`,
  `domain/repository/ExpenseRepository.kt`, `data/local/ExpenseEntity.kt`, `data/local/ExpenseDao.kt`,
  `data/local/AppDatabase.kt`, `di/DatabaseModule.kt`, `data/repository/ExpenseRepositoryImpl.kt`,
  `data/remote/GeminiReceiptAnalyzer.kt`, `ui/screens/home/HomeViewModel.kt`,
  `ui/screens/home/HomeScreen.kt`, `ui/screens/review/ReviewExpenseViewModel.kt` e
  `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt`; criar
  `app/schemas/com.oncheck.app.data.local.AppDatabase/3.json`.
- **Como:**
  1. **Domínio.** `Expense.id` vira `val id: String = UUID.randomUUID().toString()` e `amount`
     vira `val amountCents: Long`. `ExtractedReceiptData.amount` vira `val amountCents: Long`.
  2. **Entidade.** Em `ExpenseEntity`: `@PrimaryKey val id: String`, sem `autoGenerate`, e
     `val amountCents: Long`. Ajuste `toDomain` e `fromDomain`.
  3. **Repositório.** `ExpenseDao.insert` continua devolvendo `Long`, que é o id de linha do
     SQLite. `ExpenseRepository.saveExpense` passa a devolver `Unit`.
  4. **Banco.** `version = 3`, com esta migration registrada em `DatabaseModule`:

     ```kotlin
     val MIGRATION_2_3 = object : Migration(2, 3) {
         override fun migrate(db: SupportSQLiteDatabase) {
             db.execSQL("""CREATE TABLE IF NOT EXISTS expenses_new (
                 id TEXT NOT NULL PRIMARY KEY,
                 merchantName TEXT NOT NULL,
                 amountCents INTEGER NOT NULL,
                 date INTEGER NOT NULL,
                 category TEXT NOT NULL,
                 notes TEXT
             )""".trimIndent())
             db.execSQL("""INSERT INTO expenses_new (id, merchantName, amountCents, date, category, notes)
                 SELECT lower(substr(h, 1, 8) || '-' || substr(h, 9, 4) || '-' || substr(h, 13, 4) || '-' ||
                            substr(h, 17, 4) || '-' || substr(h, 21, 12)),
                        merchantName, CAST(ROUND(amount * 100) AS INTEGER), date, category, notes
                 FROM (SELECT *, hex(randomblob(16)) AS h FROM expenses)""".trimIndent())
             db.execSQL("DROP TABLE expenses")
             db.execSQL("ALTER TABLE expenses_new RENAME TO expenses")
         }
     }
     ```

  5. Rode `./gradlew :app:kspDebugKotlin` para gerar `3.json`.
  6. **Analyzer.** Troque `json.getDouble("amount")` por
     `MoneyFormatter.centsFromText(json.optString("amount"))`, e trate `null` como falha de
     análise com a mensagem `Não foi possível ler o valor da nota.`.
  7. **Telas.** `HomeViewModel.monthTotal` vira `Long`, com `sumOf(Expense::amountCents)`.
     `HomeScreen` troca o `formatCurrency` privado por `MoneyFormatter.format`. Em
     `ReviewExpenseViewModel`, o campo é preenchido com `MoneyFormatter.formatPlain(receipt.amountCents)`
     e lido com `MoneyFormatter.parseToCents(form.amount)`.
  8. **Teste.** Em `MigrationTest`: `migrate 2 para 3 preserva as despesas`. Crie o banco na
     versão 2, insira duas despesas com `amount = 45.9` e `amount = 120.0`, rode a migration
     `2 → 3` com validação e confira: duas linhas;
     `amountCents` igual a `4590` e a `12000`; cada `id` casa com
     `[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}`; as demais colunas iguais.
- **Critérios de aceitação:**
  - [ ] `grep -rn "Double" app/src/main/java` só encontra `centsFrom(value: Double)`.
  - [ ] `ExpenseRepository.saveExpense` devolve `Unit`.
  - [ ] `MigrationTest` cobre 1 → 2 e 2 → 3, e passa.
  - [ ] Na tela, uma despesa de R$ 45,90 continua aparecendo como `R$ 45,90`.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug`.
- **Não fazer:** renomear a coluna `category`. Criar a coluna de centavos como `REAL`.
- **Ponto de verificação:** rode testes e build antes de seguir.

### M0.21 — Colunas de sincronização

- **O que:** acrescentar à entidade as colunas de que a sincronização vai precisar, com
  migration 3 → 4.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/data/local/SyncStatus.kt` e
  `app/schemas/com.oncheck.app.data.local.AppDatabase/4.json`; alterar `data/local/ExpenseEntity.kt`,
  `data/local/ExpenseDao.kt`, `data/local/AppDatabase.kt`, `di/DatabaseModule.kt`,
  `data/repository/ExpenseRepositoryImpl.kt` e `MigrationTest.kt`.
- **Como:**
  1. Crie o enum. O Room guarda enum como texto, sem conversor.

     ```kotlin
     package com.oncheck.app.data.local

     enum class SyncStatus { LOCAL, PENDING, SYNCED }
     ```

  2. Acrescente à entidade, mantendo os campos que já existem:

     ```kotlin
     @Entity(tableName = "expenses", indices = [Index("ownerId", "updatedAt")])
     data class ExpenseEntity(
         // campos existentes
         val ownerId: String? = null,
         @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
         @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
         val deletedAt: Long? = null,
         @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
     )
     ```

  3. `version = 4`, com esta migration registrada em `DatabaseModule`:

     ```kotlin
     val MIGRATION_3_4 = object : Migration(3, 4) {
         override fun migrate(db: SupportSQLiteDatabase) {
             db.execSQL("ALTER TABLE expenses ADD COLUMN ownerId TEXT")
             db.execSQL("ALTER TABLE expenses ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
             db.execSQL("ALTER TABLE expenses ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
             db.execSQL("ALTER TABLE expenses ADD COLUMN deletedAt INTEGER")
             db.execSQL("ALTER TABLE expenses ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'LOCAL'")
             db.execSQL("UPDATE expenses SET createdAt = date, updatedAt = date")
             db.execSQL(
                 "CREATE INDEX IF NOT EXISTS index_expenses_ownerId_updatedAt " +
                     "ON expenses (ownerId, updatedAt)",
             )
         }
     }
     ```

  4. Rode `./gradlew :app:kspDebugKotlin` para gerar `4.json`.
  5. Em `ExpenseDao.observeAll`, acrescente `WHERE deletedAt IS NULL` à consulta.
  6. Em `ExpenseRepositoryImpl.saveExpense`, preencha `createdAt` e `updatedAt` com
     `System.currentTimeMillis()` ao converter para entidade.
  7. **Teste.** Em `MigrationTest`: `migrate 3 para 4 preserva as despesas e preenche as datas`.
     Na versão 3, insira uma despesa com `date = 1700000000000`. Depois de rodar a migration
     `3 → 4` com validação, confira `createdAt` e `updatedAt`
     iguais ao `date`, `ownerId` e `deletedAt` nulos, `syncStatus` igual a `LOCAL`, e uma linha em
     `sqlite_master` para o índice `index_expenses_ownerId_updatedAt`.
- **Critérios de aceitação:**
  - [ ] `4.json` está commitado, e `MigrationTest` cobre 1 → 2, 2 → 3 e 3 → 4.
  - [ ] O índice existe com exatamente esse nome.
  - [ ] `./gradlew :app:testDebugUnitTest :app:assembleDebug` passam.
- **Verificação:** os dois comandos acima.
- **Não fazer:** implementar exclusão lógica, restauração ou envio à nuvem. Aqui só as colunas.
- **Ponto de verificação:** rode testes e build.

## 5. Fora do escopo

- Editar e excluir despesa, que passa a usar `deletedAt`: `feat/editar-excluir-despesa`.
- Motor de sincronização e preenchimento de `ownerId`: `feat/contas/sincronizacao`.
- Expor `createdAt` e `updatedAt` no `Expense` do domínio: entra com o primeiro branch que
  precisar deles.
- Foto do recibo na entidade (versão 5 do banco): `feat/ia/foto-do-recibo`.

## 6. Pegadinhas

- Não volte a usar `NumberFormat` para dinheiro: além de não ser seguro entre threads, ele põe um
  espaço inseparável (`\u00A0`) entre `R$` e o número. O `MoneyFormatter` monta o texto por conta
  própria, com espaço comum.
- O Room só aceita a migration se a tabela final for idêntica ao que a entidade descreve,
  inclusive `NOT NULL`, valores padrão e nomes de colunas. Por isso os `defaultValue` da entidade
  são iguais aos da migration.
- O nome do índice tem de ser exatamente o que o Room gera: `index_`, a tabela, `_`, e as
  colunas separadas por `_`.
- Depois de mudar a entidade, rode `kspDebugKotlin` antes de `testDebugUnitTest`: o schema novo
  sai do KSP, e o `MigrationTestHelper` lê os schemas da pasta de schemas.
- Em `sqlite_master`, a tabela `expenses` tem também `sqlite_autoindex_expenses_1`, o índice
  automático da chave primária de texto. Procure o índice da sincronização pelo nome.
- Se `MigrationTest` reclamar que não encontra o schema, a pasta de schemas não está chegando
  como asset. Os JSON devem aparecer em `assets/` dentro de
  `app/build/outputs/apk/debug/app-debug.apk`, no caminho do passo 3 de M0.19. Se ainda assim não
  funcionar, pare e relate: mudar esses testes para `androidTest` é uma decisão da pessoa.
- Robolectric baixa o Android da API do `compileSdk` na primeira execução. Precisa de internet.

## 7. Commits sugeridos

```text
feat(domain): MoneyFormatter para centavos
test(domain): cobrir MoneyFormatter
build(room): exportar schemas e testar migrations
refactor(data): ids UUID e valores em centavos
feat(data): colunas de sincronização
```

## 8. Para a pessoa revisar

- Instale o app novo por cima do antigo, sem desinstalar. As despesas de antes aparecem com os
  mesmos valores e a mesma categoria.
- Escaneie uma nota: o valor lido pela IA vem certo no formulário.
- No campo de valor, digite `12,34`, depois `12.34` e depois `1.234,56`, salvando cada um, e
  confira os valores na lista.
- Em `app/schemas/`, confira que há um JSON para cada versão de 1 a 4.
