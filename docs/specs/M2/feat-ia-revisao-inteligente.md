# Spec — `feat/ia/revisao-inteligente`

| | |
|---|---|
| Fase | M2 · Prioridade P0 · Tamanho M |
| Depende de | `spike/benchmark-extracao` (já na `main`) |
| Épico | IA de recibos |
| Issues | M2.18, M2.19, M2.20, M2.21 |
| Adequado para | Copilot sozinho nas tarefas de formulário (M2.20 e M2.21); ZCode nas duas primeiras, que passam a foto e o texto de uma tela para a outra. |

## 1. Resultado esperado

Na revisão, o usuário vê a foto da nota e o texto que foi lido, os campos duvidosos vêm
destacados, a data é escolhida num calendário e o valor é digitado com vírgula, sem se preocupar
com formato.

## 2. Contexto

A revisão é onde o usuário confia ou corrige a IA. Hoje ela mostra só campos de texto, com a data
para digitar em `AAAA-MM-DD`, e nada indica o que veio incerto. A confiança por campo e os avisos
já existem desde M2.1 e M2.12. Este branch os mostra.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseForm.kt` e `ExpenseFormState`:
   o formulário que será ampliado.
2. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseScreen.kt` e
   `ReviewExpenseViewModel.kt`: como o recibo chega e como o formulário é preenchido.
3. `app/src/main/java/com/oncheck/app/domain/model/ExtractedReceiptData.kt`: `confidence` e
   `warnings`.
4. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt`: `analyzeImage`, a
   galeria e a câmera.
5. `app/src/main/java/com/oncheck/app/domain/model/MoneyFormatter.kt`.
6. `app/src/main/java/com/oncheck/app/ui/common/Formatters.kt`.

**Estado atual:** o formulário tem cinco campos de texto ou menu. A data é um campo de texto
livre. A imagem escolhida é um `Uri` que vale só enquanto a tela do scanner existe.

## 3. Decisões já tomadas

- Foto e texto reconhecido viajam junto com o resultado da IA, em `ExtractedReceiptData`.
- A foto é copiada para o cache do app antes da análise, e o que viaja é o caminho do arquivo.
- Campo com confiança `BAIXA` aparece como erro, com "Confira este campo", e o primeiro deles
  recebe o foco. `MEDIA` não muda nada na tela.
- Data é escolhida no `DatePicker` do Material 3 e continua guardada como texto ISO no estado do
  formulário.
- Valor aceita só dígitos, interpretados como centavos, e é formatado enquanto o usuário digita.
- Galeria passa a usar o Photo Picker, que não pede permissão.

## 4. Tarefas

### M2.18 — Foto da nota e texto reconhecido

- **O que:** levar a foto e o texto do OCR até a revisão e mostrá-los.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/ui/screens/scanner/ReceiptImageCache.kt`;
  alterar `domain/model/ExtractedReceiptData.kt`, `domain/receipt/ReceiptAnalysisCoordinator.kt`,
  `ui/screens/scanner/ScannerViewModel.kt`, `ScannerScreen.kt`,
  `ui/screens/review/ReviewExpenseScreen.kt`, `res/values/strings.xml`.
- **Como:**
  1. `ExtractedReceiptData` ganha `val rawText: String? = null` e `val imagePath: String? = null`.
  2. `ReceiptImageCache`, com uma função que copia o conteúdo de um `Uri` para
     `cacheDir/receipt-<timestamp>.jpg` e devolve o `File`. Roda em `Dispatchers.IO`.
  3. Em `ScannerScreen.analyzeImage`, copie para o cache antes de decodificar, e decodifique o
     arquivo copiado. Assim câmera e galeria passam a deixar um arquivo no cache.
  4. `ScannerViewModel.analyzeReceipt(bitmap, imagePath)`: em sucesso, grava `imagePath` no
     resultado. O coordenador grava `rawText` com o texto do OCR.
  5. Na revisão, acima do formulário: miniatura da foto, de 96 dp com cantos arredondados, tocável
     para abrir em tela cheia; e um botão "Ver texto reconhecido" que expande um cartão com o
     texto, selecionável.
- **Critérios de aceitação:**
  - [ ] A miniatura aparece quando a despesa veio de um recibo, e não aparece no cadastro manual.
  - [ ] Tocar na miniatura abre a foto inteira; tocar de novo fecha.
  - [ ] O texto reconhecido aparece quando existe.
  - [ ] `./gradlew :app:assembleDebug` passa.
- **Verificação:** o comando. No aparelho: escanear, ver a miniatura e o texto; depois abrir
  "Adicionar manualmente" e ver que nenhum dos dois aparece.
- **Não fazer:** salvar a foto em definitivo. Isso é `feat/ia/foto-do-recibo`.

### M2.19 — Campos duvidosos e aviso de offline

- **O que:** destacar o que veio com confiança baixa e avisar quando o resultado é do modo
  offline.
- **Arquivos:** alterar `ui/screens/review/ExpenseForm.kt`, `ReviewExpenseScreen.kt`,
  `res/values/strings.xml`.
- **Como:**
  1. `ExpenseForm` ganha o parâmetro `confidence: ReceiptConfidence? = null`.
  2. Para cada campo, se a confiança dele for `BAIXA`: `isError = true` e `supportingText` com
     "Confira este campo" (recurso `review_check_field`).
  3. O primeiro campo em `BAIXA`, na ordem estabelecimento, valor, data, categoria, recebe o foco
     ao abrir, com `FocusRequester` num `LaunchedEffect`.
  4. Se `warnings` contém `OFFLINE_MODE`, mostre acima do formulário um cartão com "Sem internet:
     os campos foram lidos da foto. Confira antes de salvar." (recurso `review_offline_banner`).
- **Critérios de aceitação:**
  - [ ] Um resultado com valor em `BAIXA` abre a revisão com o campo valor em erro e focado.
  - [ ] Sem confiança nenhuma (cadastro manual e edição), o formulário fica igual ao de hoje.
  - [ ] Em modo avião com nota nítida, o aviso aparece.
- **Verificação:** `./gradlew :app:assembleDebug`. No aparelho: escanear uma nota amassada.
- **Não fazer:** bloquear o salvar por causa de confiança baixa. A decisão é do usuário.

### M2.20 — Calendário e máscara de valor

- **O que:** trocar a data digitada pelo calendário, e o valor livre pela máscara.
- **Arquivos:** alterar `domain/model/MoneyFormatter.kt`, `ui/screens/review/ExpenseForm.kt`,
  `res/values/strings.xml`; criar
  `app/src/test/java/com/oncheck/app/domain/model/MoneyFormatterMaskTest.kt`.
- **Como:**
  1. Em `MoneyFormatter`, a função da máscara:

     ```kotlin
     /** Deixa só os dígitos e os interpreta como centavos. "" -> ""; "1" -> "0,01". */
     fun maskAmountInput(raw: String): String
     ```

     | Entrada | Saída |
     |---|---|
     | `""` | `""` |
     | `"1"` | `"0,01"` |
     | `"1299"` | `"12,99"` |
     | `"123456"` | `"1.234,56"` |
     | `"12,50"` colado | `"12,50"` |
     | `"R$ 1.234,56"` colado | `"1.234,56"` |
     | `"abc"` | `""` |

  2. O campo de valor usa `KeyboardOptions(keyboardType = KeyboardType.Decimal)`, `singleLine`, e
     `onValueChange` aplicando `MoneyFormatter.maskAmountInput` no que chegou.
  3. A data vira um campo só de leitura, mostrando `formatDate`, com o ícone de calendário. Ao
     tocar, abre `DatePickerDialog` do Material 3 com `rememberDatePickerState`. Ao confirmar, o
     estado recebe a data em ISO.
  4. O rótulo deixa de dizer o formato: "Data".
- **Critérios de aceitação:**
  - [ ] Os sete casos da máscara passam em teste.
  - [ ] Digitar `1250` no valor mostra `12,50`, e salvar grava 1250 centavos.
  - [ ] Apagar com o botão de voltar funciona até esvaziar o campo.
  - [ ] Escolher uma data no calendário salva o dia escolhido, nem um antes nem um depois.
  - [ ] O valor vindo da IA continua aparecendo certo no campo.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug`. No aparelho: digitar,
  apagar, colar, e escolher uma data.
- **Não fazer:** aceitar negativo. Mostrar segundos ou hora.

### M2.21 — Photo Picker

- **O que:** trocar o seletor de galeria pelo Photo Picker.
- **Arquivos:** alterar `ui/screens/scanner/ScannerScreen.kt`.
- **Como:** troque `ActivityResultContracts.GetContent()` por
  `ActivityResultContracts.PickVisualMedia()`, e o `launch("image/*")` por
  `launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))`. A cópia
  para o cache feita em M2.18 passa a ser obrigatória: o acesso à imagem escolhida expira.
  No emulador de API 37, o `GetContent("image/*")` atual já abre o Photo Picker do sistema, com
  dois avisos iniciais, e o app já não declara permissão de armazenamento. A troca para
  `PickVisualMedia` torna isso explícito e vale para versões antigas.
- **Critérios de aceitação:**
  - [ ] Escolher uma foto não pede permissão de armazenamento.
  - [ ] O app não declara permissão de armazenamento no manifest.
  - [ ] A análise segue funcionando com a foto escolhida.
- **Verificação:** `./gradlew :app:assembleDebug` e
  `grep -n "READ_EXTERNAL_STORAGE\|READ_MEDIA_IMAGES" app/src/main/AndroidManifest.xml` sem
  resultado. No aparelho: escolher uma foto da galeria.
- **Não fazer:** pedir permissão de mídia. O Photo Picker existe para não precisar dela.

## 5. Fora do escopo

- Guardar a foto com a despesa: `feat/ia/foto-do-recibo`.
- Zoom por pinça na foto: é polimento, em `feat/empty-states-polimento`.
- Mudar o modo de extração padrão: só por ADR, em `spike/benchmark-extracao`.

## 6. Pegadinhas

- O `DatePicker` do Material 3 trabalha em millis UTC. Converter com o fuso do aparelho desloca o
  dia em um nos fusos a oeste de Greenwich, que é o caso do Brasil. Use `ZoneOffset.UTC` nas duas
  pontas: para abrir e para ler.
- A máscara reconstrói o texto a cada tecla. Se o cursor saltar para o início, envolva com
  `TextFieldValue` ou posicione o cursor no fim em `onValueChange`.
- Colar "R$ 1.234,56" no campo de valor: a máscara deixa só os dígitos, e o resultado é o mesmo
  valor. É o comportamento desejado.
- O campo de data só de leitura precisa de `enabled = true` e `readOnly = true`, senão o toque não
  abre o calendário.
- `ImageDecoder` exige API 28. O projeto já tem o caminho alternativo; não duplique.

## 7. Commits sugeridos

```text
feat(review): mostrar a foto da nota e o texto reconhecido
feat(review): destacar campos de baixa confianca e avisar do modo offline
feat(review): calendario de data e mascara de valor
test(domain): cobrir a mascara de valor
feat(scanner): Photo Picker no lugar do seletor de galeria
```

## 8. Para a pessoa revisar

- Escanear uma nota amassada: ver o campo errado destacado antes de tocar em qualquer coisa.
- Digitar `1250` no valor; apagar tudo; colar um valor com `R$`.
- Escolher uma data no calendário, salvar, e ver a data certa na lista.
- Em modo avião com uma nota nítida: aviso de offline, campos preenchidos.
