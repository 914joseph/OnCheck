# Spec — `feat/compartilhar-imagem`

| | |
|---|---|
| Fase | M7 · Prioridade P2 · Tamanho P |
| Depende de | `feat/ia/foto-do-recibo` e `feat/compartilhar-nota-link` (já na `main`) |
| Épico | — |
| Issues | M7.4 (#211) |
| Adequado para | Copilot sozinho na implementação; a conferência do seletor do sistema é no emulador. |

## 1. Resultado esperado

No detalhe da despesa, **Compartilhar** envia a foto do recibo ou um cartão de resumo pela folha do Android. O arquivo sai por `FileProvider`, sem `file://`. O cartão mostra só estabelecimento, valor, data e categoria. O cache de compartilhamento não cresce. Cancelar a folha não mostra erro.

## 2. Contexto

O roadmap (M7.4) pede compartilhar a foto ou um cartão pelo sistema, sem backend. O detalhe já tem **Compartilhar**, mas só para o link da M7.1, que exige conta. A foto pessoal fica em `filesDir/receipts/<expenseId>.jpg` e não pode ser exposta como caminho privado. Este branch acrescenta o envio local da imagem, inclusive no modo visitante.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: bloco `feat/compartilhar-imagem`.
2. `docs/specs/M7/feat-compartilhar-nota-link.md`: o diálogo atual de **Compartilhar** e o que o link já faz.
3. `ui/screens/detail/ExpenseDetailScreen.kt` e `ExpenseDetailViewModel.kt`: ícone, diálogo e `ACTION_SEND` do link.
4. `data/local/ReceiptPhotoStore.kt`: a foto privada e a limpeza do cache de escaneamento.
5. `domain/model/Expense.kt`, `MoneyFormatter.kt` e `ui/common/Formatters.kt`: campos e formato pt-BR.
6. `AndroidManifest.xml` e `app/src/main/res/values/strings.xml`.
7. `docs/AVALIACAO.md`: caso AV-44.

**Estado atual:** o detalhe edita, exclui e, com conta, cria o link da nota. Não há `FileProvider`. A foto não sai do armazenamento privado. O visitante, ao tocar em **Compartilhar**, só lê "Entre para compartilhar esta nota."

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Uma ação, três destinos.** O ícone **Compartilhar** abre um diálogo com **Compartilhar cartão**, **Compartilhar foto** (só se a despesa tiver `receiptPhotoPath`) e **Compartilhar link**. O link continua o fluxo da M7.1, com a mesma exigência de conta. Cartão e foto são locais e funcionam sem login.
- **FileProvider.** Autoridade `com.oncheck.app.fileprovider`. `exported=false`, `grantUriPermissions=true`. Só `cache-path` `share/` entra em `res/xml/file_paths.xml`. A foto original em `filesDir/receipts/` não é exposta.
- **Cópia temporária.** A foto é copiada para `cacheDir/share/share-photo.jpg`. O cartão é gravado em `cacheDir/share/share-card.jpg`. O `ACTION_SEND` usa `image/jpeg`, `EXTRA_STREAM` com o `content://`, `ClipData` e `FLAG_GRANT_READ_URI_PERMISSION`. Nunca `file://`.
- **Cartão.** Lista fechada: estabelecimento, valor com `MoneyFormatter.format`, data `dd/MM/yyyy` no fuso do aparelho e rótulo da categoria. Fora: id da despesa, `ownerId`, e-mail, observações, local, coordenadas, itens, origem e caminho da foto.
- **Limpeza.** Antes de gravar um arquivo novo, apague o conteúdo de `cacheDir/share/`. Ao abrir o detalhe, apague arquivos dessa pasta com mais de um dia. Falha ao preparar apaga o arquivo parcial. Não apague na hora em que a folha abre: o app de destino ainda pode ler. Cancelar a folha não é falha e não mostra mensagem.
- **Erros.** Sem app para receber: "Não foi possível compartilhar a imagem." Foto ausente ou ilegível: "Não foi possível compartilhar a foto." Falha ao montar o cartão: "Não foi possível compartilhar o cartão." Sem foto, o botão da foto não aparece.
- **Sem migration e sem dependência nova.** `FileProvider` vem do AndroidX já no classpath.

## 4. Tarefas

### M7.4 — Compartilhar a foto ou o cartão da despesa

- **O que:** no detalhe, enviar a foto ou o cartão de resumo pela folha do sistema, com `FileProvider`.
- **Arquivos:** criar `domain/model/ExpenseShareCard.kt`, `domain/repository/ExpenseImageShareStore.kt`, `data/local/ExpenseImageShareStoreImpl.kt`, `data/local/ExpenseShareCardRenderer.kt`, `res/xml/file_paths.xml`, testes; alterar `AndroidManifest.xml`, `di/DatabaseModule.kt`, `ExpenseDetailScreen.kt`, `ExpenseDetailViewModel.kt`, `strings.xml`, `docs/AVALIACAO.md`, `docs/ROADMAP.md`.
- **Como:**
  1. `ExpenseShareCard.from(expense, zoneId)` monta os quatro textos. Tabela de casos abaixo.
  2. `ExpenseImageShareStore` prepara o JPEG temporário, devolve o caminho absoluto e limpa o cache. A implementação copia a foto ou desenha o cartão em `Dispatchers.IO`.
  3. Declare o `FileProvider` no manifest. A tela obtém o `content://` e abre `Intent.createChooser`.
  4. O diálogo de **Compartilhar** mostra as ações de imagem e o atalho do link. O diálogo do link permanece o da M7.1.
  5. `LaunchedEffect` dispara a folha quando o caminho temporário fica pronto e consome o estado. `ActivityNotFoundException` vira a mensagem em português. Voltar da folha sem escolher app não altera o estado.
  6. Atualize o AV-44.
- **Critérios de aceitação:**
  - [ ] O compartilhamento abre o seletor do sistema com a imagem.
  - [ ] O cartão mostra dados da despesa sem informação sensível.
  - [ ] O arquivo temporário é limpo.
  - [ ] Cancelar não gera erro.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.ExpenseShareCardTest" --tests "com.oncheck.app.data.local.ExpenseImageShareStoreImplTest" --tests "com.oncheck.app.ui.screens.detail.ExpenseDetailViewModelTest"`. Depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: compartilhar cartão, compartilhar foto, cancelar a folha; conferir que o seletor recebe a imagem e que o detalhe não mostra erro ao cancelar.
- **Não fazer:** link compartilhável (já na M7.1), despesa da família, `file://`, expor `filesDir`.
- **Ponto de verificação:** os testes do cartão, do store e do ViewModel passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| cartão | Padaria, 1234 centavos, Alimentação, data conhecida | estabelecimento, `R$ 12,34`, `dd/MM/yyyy`, `Alimentação` |
| observações | notes = "CPF 000" | o cartão não contém o texto |
| local | endereço e coordenadas | o cartão não contém o endereço |
| id | UUID da despesa | o cartão não contém o id |
| itens | lista com nome e preço | o cartão não contém o nome do item |
| limpeza | dois preparos seguidos | só o arquivo do segundo permanece |
| cache velho | arquivo com mais de um dia | some em `clearStale` |
| cache novo | arquivo de agora | permanece em `clearStale` |

## 5. Fora do escopo

- Link, deep link e importação: `feat/compartilhar-nota-link`.
- Tema e tela de configurações: os outros branches de M7.
- Compartilhar despesa da família.
- Subir a foto pessoal no motor de sync.

## 6. Pegadinhas

- `file://` no `EXTRA_STREAM`: o Android 7+ recusa. Use `FileProvider`.
- Expor `filesDir/receipts/` no `file_paths.xml`. Só `cacheDir/share/`.
- Apagar o JPEG no instante em que a folha abre: o destino ainda não leu.
- Tratar o cancelamento da folha como `ActivityNotFoundException`.
- Pedir login para cartão ou foto. Só o link exige conta.
- Colocar observação, local ou id no cartão.
- Deixar `cacheDir/share/` acumular um arquivo por toque.
- Esquecer `ClipData` e `FLAG_GRANT_READ_URI_PERMISSION` no chooser.
- Texto do cartão ou da folha como literal no composable.

## 7. Commits sugeridos

```text
docs(compartilhar): spec da imagem da nota     refs #211
feat(compartilhar): foto e cartão da despesa   refs #211
docs(avaliacao): caso da imagem compartilhada  refs #211
```

## 8. Para a pessoa revisar

- Detalhe de uma nota com foto: **Compartilhar** oferece cartão, foto e link. A folha do sistema abre com a imagem.
- Nota sem foto: só cartão e link.
- Abra o JPEG do cartão: estabelecimento, valor, data e categoria; sem observação, local ou id.
- Cancele a folha: o detalhe continua igual, sem mensagem de erro.
- Visitante consegue enviar cartão e foto; o link ainda pede para entrar.
- Depois de dois compartilhamentos, `cacheDir/share/` não guarda o arquivo anterior.
