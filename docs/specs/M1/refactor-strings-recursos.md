# Spec — `refactor/strings-recursos`

| | |
|---|---|
| Fase | M1 · Prioridade P1 · Tamanho P |
| Depende de | `feat/tema-material3` (já na `main`) |
| Épico | — |
| Issues | M1.7 |
| Adequado para | Copilot sozinho. É uma troca mecânica, com conferência por `grep`. |

## 1. Resultado esperado

Todo texto que o app mostra está em `app/src/main/res/values/strings.xml`, e nenhum composable
tem literal de texto.

## 2. Contexto

Os textos estão fixos dentro dos composables e o nome do app está fixo no manifest. Antes de o
projeto crescer, vale passar tudo para recurso, porque é o padrão Android, evita digitação
divergente e deixa a tradução possível. Quanto mais telas existirem, maior a troca.

**Leia antes de começar**

1. `app/src/main/res/values/` (criada em `feat/tema-material3`): o padrão de XML do projeto.
2. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt` e
   `ui/screens/home/CategoryDialogs.kt`, `ui/screens/review/ReviewExpenseScreen.kt`,
   `ui/screens/scanner/ScannerScreen.kt`: os quatro arquivos com texto.

**Estado atual:** não existe `strings.xml`. O manifest declara `android:label="OnCheck"`.

## 3. Decisões já tomadas

- Um arquivo só, `values/strings.xml`, em português do Brasil. Sem pasta de tradução por
  enquanto.
- Nome do recurso: `<tela ou assunto>_<elemento>`, em minúsculas com sublinhado. Ações
  compartilhadas começam com `action_`.
- Mensagens de erro criadas fora da interface (em repositórios e ViewModels) continuam em Kotlin.
  Elas não têm acesso a recursos, e trocar isso por erros tipados é outra tarefa.
- Em `HomeScreen`, o título da barra, `Text("OnCheck")`, passa a usar
  `stringResource(R.string.app_name)`.

## 4. Tarefas

### M1.7 — Extrair os textos para recurso

- **O que:** criar `strings.xml` com todos os textos e trocar cada literal por `stringResource`.
- **Arquivos:** criar `app/src/main/res/values/strings.xml`; alterar
  `app/src/main/AndroidManifest.xml`, `HomeScreen.kt`, `CategoryDialogs.kt`,
  `ReviewExpenseScreen.kt` e `ScannerScreen.kt`.
- **Como:** use estes nomes, para dois agentes não inventarem nomes diferentes:

  | Recurso | Texto |
  |---|---|
  | `app_name` | OnCheck |
  | `action_scan` | Escanear |
  | `action_ok` | OK |
  | `action_edit` | Editar |
  | `action_delete` | Excluir |
  | `action_close` | Fechar |
  | `action_confirm` | Confirmar |
  | `action_cancel` | Cancelar |
  | `action_retry` | Tentar novamente |
  | `action_back` | Voltar |
  | `home_month_total` | Total deste mês |
  | `home_filter_by_category` | Filtrar por categoria |
  | `home_filter_all` | Todas |
  | `home_empty_list` | Nenhuma despesa encontrada. Escaneie um recibo para começar. |
  | `expense_subtitle` | `%1$s · %2$s` |
  | `category_add` | Adicionar categoria |
  | `category_manager_title` | Categorias |
  | `category_default_badge` | Padrão |
  | `category_new` | Nova Categoria |
  | `category_editor_new_title` | Nova Categoria |
  | `category_editor_edit_title` | Editar Categoria |
  | `category_name_label` | Nome da categoria |
  | `category_delete_title` | Excluir categoria |
  | `category_delete_message` | Excluir '%1$s'? As despesas vinculadas serão movidas para '%2$s'. |
  | `category_delete_last_error` | A última categoria não pode ser excluída. |
  | `category_action_error_title` | Não foi possível atualizar as categorias |
  | `review_title` | Revisar despesa |
  | `review_merchant_label` | Estabelecimento |
  | `review_amount_label` | Valor |
  | `review_date_label` | Data (AAAA-MM-DD) |
  | `review_category_label` | Categoria |
  | `review_notes_label` | Observações (opcional) |
  | `review_confirm` | Confirmar e salvar |
  | `scanner_title` | Analisar recibo |
  | `scanner_hint` | Fotografe ou selecione uma imagem para extrair os dados com Gemini. |
  | `scanner_selected_image_description` | Imagem do recibo selecionada |
  | `scanner_analyzing` | Analisando imagem… |
  | `scanner_select_image` | Selecionar imagem |
  | `scanner_open_camera` | Abrir câmera |
  | `scanner_camera_active` | Câmera ativa |
  | `scanner_take_photo` | Tirar foto |

  Regras da troca:

  1. `Text("Total deste mês")` vira `Text(stringResource(R.string.home_month_total))`.
  2. Texto com variável vira recurso com posição: `"%1$s · %2$s"` e
     `stringResource(R.string.expense_subtitle, expense.category.label, date)`.
  3. `contentDescription = "..."` também vai para recurso.
  4. Em `HomeScreen`, o botão hoje desenhado com `Text("+")` passa a ser
     `Icon(Icons.Default.Add, contentDescription = stringResource(R.string.category_add))`.
     `Icons.Default.Add` está no conjunto básico de ícones, já incluído.
  5. No manifest, `android:label` vira `@string/app_name`.
- **Critérios de aceitação:**
  - [ ] `grep -rnE 'Text\(\s*"' app/src/main/java` não retorna nada.
  - [ ] `grep -rn 'contentDescription = "' app/src/main/java` não retorna nada.
  - [ ] `grep -n 'android:label="' app/src/main/AndroidManifest.xml` não retorna nada.
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:lintDebug` passam sem aviso novo de
    recurso não usado ou não traduzido.
  - [ ] O texto na tela é idêntico ao de antes, inclusive maiúsculas e pontuação.
- **Verificação:** os três `grep` e os dois comandos do Gradle. No aparelho: percorra as quatro
  telas e abra os três diálogos de categoria.
- **Não fazer:** renomear recursos da lista. Criar `values-en`. Traduzir. Mexer em mensagens de
  erro de repositório.
- **Ponto de verificação:** rode os `grep` antes de anunciar a tarefa como pronta.

## 5. Fora do escopo

- Traduções: não está planejado.
- Mensagens de erro do domínio em recurso: viram issue própria se o projeto internacionalizar.
- Textos das telas novas: cada tela já nasce usando `strings.xml`, como pede o `AGENTS.md`.

## 6. Pegadinhas

- Apóstrofo em XML de recurso precisa de `\`, senão o build quebra. Em
  `category_delete_message`, os apóstrofos em torno de `%1$s` e `%2$s` são `\'`.
- Reticências e a cedilha são caracteres normais em UTF-8. Não use entidade HTML.
- `stringResource` só pode ser chamado dentro de um composable. Texto usado fora de um
  composable, como em um argumento de navegação, fica em Kotlin.
- Um recurso com dois parâmetros e sem número de posição (`%s · %s`) é rejeitado pelo lint. Use
  `%1$s` e `%2$s`.
- Depois da troca, o título do diálogo "Nova Categoria" e o botão "Nova Categoria" ficam com o
  mesmo texto em recursos diferentes. É intencional: são lugares diferentes.

## 7. Commits sugeridos

```text
refactor(ui): extrair textos para strings.xml
```

## 8. Para a pessoa revisar

- Percorra as telas no aparelho comparando com a versão anterior. Nada deveria ter mudado
  visualmente.
- Abra os diálogos de nova categoria, de edição e de exclusão.
- Provoque um erro: tente salvar uma categoria sem nome.
