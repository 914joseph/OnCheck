# Spec — `feat/categorias-personalizadas`

| | |
|---|---|
| Fase | M0 · Prioridade P0 · Tamanho M |
| Depende de | `chore/upgrade-toolchain` (já na `main`) |
| Épico | — |
| Issues | M0.6, M0.7, M0.8, M0.9 |
| Adequado para | ZCode. A feature já existe no computador. O trabalho novo é pequeno: extrair as regras para uma classe pura e testá-la. |

## 1. Resultado esperado

O usuário cria, renomeia e exclui categorias próprias, ao lado das seis categorias padrão, que
só podem ser excluídas, e as despesas nunca ficam sem categoria.

## 2. Contexto

Na `main`, as categorias são um enum fixo de seis valores e a coluna `category` da tabela
`expenses` guarda o nome do enum. A feature já escrita troca o enum por uma tabela `categories`
com as categorias padrão e as personalizadas. Este branch coloca essa feature na `main`, tira a
duplicação de regra que ela deixou e a cobre com teste.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/data/local/AppDatabase.kt`: `MIGRATION_1_2`, o callback de
   seed e a versão do banco.
2. `app/src/main/java/com/oncheck/app/data/repository/ExpenseRepositoryImpl.kt`: as regras de
   validação e a exclusão com realocação.
3. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt`: o cálculo da categoria de
   destino na exclusão, repetido em relação ao repositório.
4. `app/src/test/java/com/oncheck/app/domain/model/ExpenseCategoryTest.kt`: o estilo de teste do
   projeto (JUnit 4, nome da função entre crases).
5. `docs/specs/M0/docs-instrucoes-para-agentes.md`: seção 2, para o procedimento da fotografia.

**Estado atual na `main`** (commit `b951a93`): `ExpenseCategory` é um `enum`, `AppDatabase` está
na versão 1 com um `TypeConverter`, e `ExpenseDao` só tem `observeAll` e `insert`.

**Arquivos deste branch na fotografia:**

```shell
git switch -c feat/categorias-personalizadas main
git checkout wip/snapshot -- \
  app/src/main/java/com/oncheck/app/data/local \
  app/src/main/java/com/oncheck/app/data/repository \
  app/src/main/java/com/oncheck/app/di \
  app/src/main/java/com/oncheck/app/domain \
  app/src/main/java/com/oncheck/app/ui/screens/home \
  app/src/main/java/com/oncheck/app/ui/screens/review
```

## 3. Decisões já tomadas

- A coluna `category` de `expenses` mantém o nome e passa a guardar o id da categoria. Como o
  nome do enum coincide com o id (`ALIMENTACAO`, `TRANSPORTE`, `LAZER`, `SAUDE`, `CASA`,
  `OUTROS`), a migration não precisa alterar a tabela `expenses`.
- Categorias personalizadas têm id na forma `custom:<uuid>`. As padrão têm o id igual ao nome.
- Ao excluir uma categoria, as despesas dela vão para "Outros". Se a excluída for "Outros", vão
  para a primeira categoria restante.
- A última categoria existente não pode ser excluída.
- As categorias padrão podem ser excluídas, mas não renomeadas: o nome delas é o mesmo para
  todos os usuários. Só as categorias criadas pelo usuário podem ser editadas.
- Textos continuam literais por enquanto. A extração para `strings.xml` é o branch
  `refactor/strings-recursos`.

## 4. Tarefas

### M0.6 — Colocar a camada de dados na árvore

- **O que:** commitar a tabela de categorias com migration e seed, e o vínculo da despesa com o
  id da categoria.
- **Arquivos:** `data/local/AppDatabase.kt`, `data/local/CategoryEntity.kt`,
  `data/local/CategoryDao.kt`, `data/local/ExpenseEntity.kt`,
  `data/repository/ExpenseRepositoryImpl.kt`, `di/DatabaseModule.kt`,
  `domain/model/ExpenseCategory.kt`, `domain/repository/ExpenseRepository.kt`.
- **Como:** traga os arquivos da fotografia. Como UI e dados só compilam juntos, leve também os
  arquivos de `ui/screens/home` e `ui/screens/review` neste commit.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:testDebugUnitTest` terminam com
    `BUILD SUCCESSFUL`.
  - [ ] `AppDatabase` declara `version = 2` e `DatabaseModule` registra `MIGRATION_1_2` e o
    callback.
  - [ ] `MIGRATION_1_2` cria `categories` com `id`, `label` e `isDefault` e insere as seis
    categorias padrão com `INSERT OR IGNORE`.
  - [ ] Nenhum `TypeConverter` de categoria sobrou em `AppDatabase.kt`.
- **Verificação:** os dois comandos do Gradle. No aparelho: com o app da versão anterior
  instalado, atualize por cima do APK; as despesas antigas aparecem com a categoria certa.
- **Não fazer:** mexer em `ScannerScreen.kt`. Ele pertence a
  `fix/scanner-decodificacao-de-imagem`.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M0.7 — Extrair as regras para `CategoryRules`

- **O que:** tirar do repositório e da tela a lógica de validação e de escolha de categoria de
  destino, colocando-a numa classe pura.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/model/CategoryRules.kt`; alterar
  `data/repository/ExpenseRepositoryImpl.kt` e `ui/screens/home/HomeScreen.kt`.
- **Como:** crie este objeto e use-o nos dois lugares:

  ```kotlin
  object CategoryRules {
      const val MAX_LABEL_LENGTH = 40

      /** Remove os espaços das pontas e valida. Lança IllegalArgumentException com mensagem para o usuário. */
      fun normalizeLabel(label: String, isDuplicate: Boolean): String

      /** Categoria que recebe as despesas de [deletedId]: "Outros" se restar, senão a primeira diferente. */
      fun fallbackCategory(categories: List<ExpenseCategory>, deletedId: String): ExpenseCategory?

      /** Só pode excluir se a categoria existe e não é a única. */
      fun canDelete(categories: List<ExpenseCategory>, deletedId: String): Boolean

      /** Só pode editar as categorias criadas pelo usuário; as padrão têm o mesmo nome para todos. */
      fun canEdit(category: ExpenseCategory): Boolean
  }
  ```

  No repositório, `isDuplicate` é `existing != null && existing.id != excludingId`, com
  `existing` vindo de `categoryDao.findByLabel`, que já ignora maiúsculas e minúsculas.

  Regras de `normalizeLabel`, nesta ordem:

  | Entrada | Saída |
  |---|---|
  | `"  Mercado  "`, não duplicado | `"Mercado"` |
  | `"   "` | erro `Informe o nome da categoria.` |
  | 40 caracteres, não duplicado | o texto sem espaços nas pontas |
  | 41 caracteres | erro `O nome da categoria deve ter no máximo 40 caracteres.` |
  | `"Mercado"`, duplicado | erro `Já existe uma categoria com esse nome.` |

- **Critérios de aceitação:**
  - [ ] As três mensagens de erro ficaram byte a byte iguais às de antes.
  - [ ] `ExpenseRepositoryImpl` e `HomeScreen` não têm mais a expressão
    `firstOrNull { it.id == ExpenseCategory.OUTROS.id ...` nem a constante de tamanho máximo.
  - [ ] O comportamento na tela não mudou.
- **Verificação:** `./gradlew :app:assembleDebug` e `grep -n "MAX_CATEGORY_NAME_LENGTH" -r app/src`
  sem resultado.
- **Não fazer:** trocar `IllegalArgumentException` por outro tipo de erro. A tela já mostra a
  mensagem da exceção.

### M0.8 — Confirmar a interface

- **O que:** conferir que os diálogos já escritos cobrem os estados pedidos, sem reescrevê-los.
- **Arquivos:** `ui/screens/home/CategoryDialogs.kt`, `ui/screens/home/HomeScreen.kt`,
  `ui/screens/home/HomeViewModel.kt`. Só leitura, a não ser que um critério falhe.
- **Critérios de aceitação:**
  - [ ] O diálogo de gerenciamento lista as categorias, com o selo "Padrão" nas padrão, e abre
    editar e excluir.
  - [ ] A confirmação de exclusão mostra a categoria de destino.
  - [ ] Com uma única categoria, o botão de excluir fica desabilitado e o texto avisa.
  - [ ] Uma falha do repositório aparece como mensagem no diálogo de criar ou editar.
  - [ ] Excluir a categoria selecionada no filtro volta o filtro para "Todas".
  - [ ] As categorias padrão não têm "Editar" habilitado, e o repositório recusa renomeá-las.
- **Verificação:** no aparelho, crie, renomeie e exclua uma categoria; tente duplicar um nome
  e tente enviar vazio. Confira que o "Editar" das categorias padrão fica desabilitado.
- **Não fazer:** reescrever os diálogos. Se um critério falhar, corrija o mínimo e diga no PR.

### M0.9 — Testar as regras e documentar

- **O que:** cobrir `CategoryRules` com testes e descrever a feature no README.
- **Arquivos:** criar
  `app/src/test/java/com/oncheck/app/domain/model/CategoryRulesTest.kt`; alterar `README.md`.
- **Como:** os casos da tabela de M0.7, mais:

  | Chamada | Resultado |
  |---|---|
  | `fallbackCategory(DEFAULT_CATEGORIES, "ALIMENTACAO")` | `OUTROS` |
  | `fallbackCategory(DEFAULT_CATEGORIES, "OUTROS")` | `ALIMENTACAO` |
  | `canDelete(DEFAULT_CATEGORIES, "LAZER")` | `true` |
  | `canDelete(listOf(ALIMENTACAO), "ALIMENTACAO")` | `false` |
  | `canDelete(DEFAULT_CATEGORIES, "NAO_EXISTE")` | `false` |
  | `canEdit(OUTROS)` | `false` |
  | `canEdit(ExpenseCategory("custom:x", "Mercado"))` | `true` |

  No `README.md`, acrescente uma seção "Categorias" depois de "Arquitetura": as seis
  categorias padrão (que podem ser excluídas, mas não renomeadas), as categorias próprias do
  usuário, e o que acontece com as despesas ao excluir uma.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.CategoryRulesTest"`
    passa, com pelo menos dez testes.
  - [ ] Cada erro é verificado pela mensagem, e não só pelo tipo da exceção.
- **Verificação:** o comando de teste acima. Depois quebre uma regra de propósito (por exemplo,
  troque `> MAX_LABEL_LENGTH` por `>=`) e confirme que um teste falha. Desfaça a quebra.
- **Não fazer:** testar só o caminho em que tudo dá certo. Os erros são o que a regra existe
  para proteger.

## 5. Fora do escopo

- Extrair textos para `strings.xml`: `refactor/strings-recursos`.
- Testar a migration com `MigrationTestHelper`: `refactor/modelo-de-dados-sync`, que também
  recupera o schema da versão 1.
- Categorias na nuvem: `feat/contas/schema-remoto`.

## 6. Pegadinhas

- `ExpenseCategory` deixou de ser `enum`. Qualquer `ExpenseCategory.entries` ou `when` exaustivo
  sobre ele deixa de compilar; a busca por valor é `ExpenseCategory.fromValue`.
- `categoryDao.reassignExpenses` e `categoryDao.deleteById` têm de acontecer na mesma
  transação, do jeito que já está em `deleteCategory`.
- `findByLabel` usa `COLLATE NOCASE`. A regra de duplicado só recebe o booleano; não refaça a
  comparação de texto na classe pura.

## 7. Commits sugeridos

```text
feat(categories): categorias padrão e personalizadas com migration
refactor(domain): extrair regras de categoria para CategoryRules
test(domain): cobrir CategoryRules
docs(readme): descrever categorias personalizadas
```

## 8. Para a pessoa revisar

- No aparelho com dados antigos: as despesas de antes continuam lá, com a categoria certa.
- Abra o diálogo de categorias: criar, editar as próprias e excluir funcionam, e excluir move
  as despesas para a categoria anunciada.
- Escaneie uma nota e confira que a categoria sugerida pela IA aparece selecionada no formulário.
