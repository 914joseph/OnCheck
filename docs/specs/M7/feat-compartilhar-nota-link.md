# Spec — `feat/compartilhar-nota-link`

| | |
|---|---|
| Fase | M7 · Prioridade P2 · Tamanho M |
| Depende de | `feat/contas/sincronizacao` (já na `main`) |
| Épico | — |
| Issues | M7.1 (#208), M7.2 (#209), M7.3 (#210) |
| Adequado para | ZCode com a pessoa no loop. Token, validade, foto sem login e o domínio do App Link são o que a pessoa confere. |

## 1. Resultado esperado

O dono logado gera um link de 7 dias para uma nota, copia ou envia pela folha do sistema e revoga quando quiser. Quem abre o link vê a nota em somente leitura, com a foto, sem precisar de conta. Link inválido, vencido ou revogado mostra mensagem. Quem está logado importa uma cópia para as próprias despesas; o visitante vê o atalho de entrar. A nota original não muda.

## 2. Contexto

O roadmap (M7.1 a M7.3) pede token opaco com validade, deep link verificado e importação. A sincronização sobe a despesa, mas **não** sobe itens nem a foto pessoal do recibo. O RLS de `expenses` só deixa o dono ler. Quem recebe o link pode estar sem sessão, então a leitura não pode ser um `select` nessa tabela. Os convites da família já usam RPC `security definer` e o esquema `oncheck://`; este branch segue o mesmo padrão de RPC e acrescenta o link HTTPS do GitHub Pages, que o AV-43 abre no navegador.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: bloco `feat/compartilhar-nota-link` e a seção 2.2 (Supabase, RLS).
2. `docs/specs/M4/feat-contas-sincronizacao.md`: itens e foto pessoal não entram no motor.
3. `docs/specs/M6/feat-familia-convites.md`: token com validade, `PendingInviteLink`, RPC e folha `ACTION_SEND`.
4. `domain/model/FamilyInviteRules.kt`, `FamilyInviteLink.kt`, `ui/navigation/PendingInviteLink.kt`, `MainActivity.kt` e `AndroidManifest.xml`.
5. `ui/screens/detail/ExpenseDetailScreen.kt` e `ExpenseDetailViewModel.kt`: o que a nota já mostra.
6. `supabase/migrations/20261218190000_family_invite_rpc.sql` e `20261209120100_enable_rls.sql`.
7. `data/local/ReceiptPhotoStore.kt`, `data/remote/SupabaseStorageDataSource.kt` e `domain/repository/ExpenseRepository.kt`.

**Estado atual:** o detalhe da despesa edita e exclui. Não há compartilhar. O schema local está na versão 12. O manifest só trata `oncheck://redefinir-senha` e `oncheck://convite`. O GitHub Pages já publica `https://914joseph.github.io/OnCheck/confirmado`. Não há Edge Function no repositório. A foto pessoal fica só em `filesDir/receipts/<expenseId>.jpg`.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Quem gera e revoga.** Só a conta dona da despesa (`expenses.owner_id = auth.uid()` e a linha local com o mesmo `ownerId`). Visitante e despesa ainda sem dono veem "Entre para compartilhar esta nota." Outra conta recebe "Só o dono pode compartilhar esta nota." Sem `ownerId` local igual ao da sessão, o repositório recusa antes da rede.
- **A despesa precisa estar no servidor.** Gerar o link faz o upsert daquela despesa se ela ainda não estiver `SYNCED`. Falha de rede: "Não foi possível criar o link." Não invente um link só local: quem recebe não leria o Room do dono.
- **Instantâneo, não a linha viva.** Itens e foto pessoal não estão no Postgres. Na criação, o servidor grava um instantâneo com lista fechada: estabelecimento, valor em centavos, data, rótulo da categoria, observações, itens (nome, quantidade, preço unitário em centavos), endereço e coordenadas se existirem, e se há foto. Não entram `owner_id`, e-mail, id da despesa, `source`, nem outras notas. Editar a nota depois não altera um link já gerado. Gerar de novo tira um instantâneo novo e revoga o anterior.
- **Token.** 32 bytes de `SecureRandom`, Base64 URL-safe sem padding (43 caracteres, alfabeto `A-Za-z0-9_-`). Único. O id da despesa nunca vai no link. Colisão tenta de novo, no máximo cinco vezes; aí "Não foi possível criar o link."
- **Validade.** 7 dias, como o convite. `now >= expiresAt` está vencido. Não existe link eterno. Revogar grava `revoked_at` e apaga a foto do bucket. Vencido ou revogado não volta a valer.
- **Um link ativo por despesa.** Índice único parcial em `expense_id` onde `revoked_at` é nulo. O detalhe, se já houver link ativo, mostra o mesmo link, a validade e **Revogar**.
- **Onde mora.** Tabela `expense_share_links` com RLS: o dono lê as próprias linhas; `anon` não tem `select`. Criar, revogar e resolver são RPC `security definer` com `search_path` vazio. `resolve_expense_share` é a única concedida a `anon` e a `authenticated`. Token malformado, inexistente, vencido ou revogado devolve o mesmo formato de linha, com `outcome` correspondente, sem vazar se a despesa existe.
- **Foto.** Bucket privado `shared-receipts`, JPEG, até 2 MB. Objeto `<token>.jpg`. O dono envia no momento de criar o link, se a nota tiver foto local. `anon` lê o objeto só enquanto existir link ativo, não vencido e não revogado com aquele token. Sem policy de `list` e sem `update`. Sem foto, a tela de visualização não reserva espaço. O download sem sessão usa leitura pública do objeto autorizado pela policy, não `downloadAuthenticated`.
- **Links.** O texto compartilhado leva o HTTPS, para o AV-43 abrir no navegador:
  `https://914joseph.github.io/OnCheck/n/?t=TOKEN`
  A página `docs/n/index.html` não mostra a nota: diz para abrir no OnCheck e oferece o esquema
  `oncheck://nota?token=TOKEN`.
  O app aceita os dois. Token vazio ou fora do alfabeto é link inválido.
- **App Link verificado.** A verificação do Android busca `https://<host>/.well-known/assetlinks.json`. No GitHub Pages de projeto, esse arquivo em `docs/.well-known/` cai em `/OnCheck/.well-known/`, não na raiz do host. Por isso o intent-filter HTTPS **não** leva `autoVerify`. O arquivo de associação entra no repositório com o pacote `com.oncheck.app` e o SHA-256 de release já publicado em `docs/evidencias/app-check-release.md` (`13a890763edecdb986537f251228b97244c62717ed1dda91d25e29332e3d63ef`), pronto para quando houver domínio próprio. Sem esse domínio, o App Link verificado fica pendente; o esquema `oncheck://nota` e a página HTTPS cobrem o emulador e o AV-43.
- **Visualização sem login.** O link abre `SharedNoteRoute` mesmo se a primeira tela seria Bem-vindo. A tela não tem editar, excluir nem o id da despesa. Mostra só o instantâneo e a foto. Não registra o token nem o conteúdo da nota no log.
- **Importar.** Só com sessão. Cria `Expense` com id novo, itens com ids novos, `source` da cópia `MANUAL`, foto copiada para o arquivo da nova despesa se o download veio. Não copia o id original nem o token. A original no servidor não é escrita. Girar a tela não importa de novo: o sucesso fica no `SavedStateHandle`. Visitante vê "Entre para importar esta nota." e **Entrar**; o token continua pendente até a pessoa entrar ou dispensar. Dono que abre o próprio link também pode importar: vira outra despesa dele.
- **Room.** Versão 13, tabela `expense_share_links` local só para o dono lembrar o link ativo (`expenseId`, `token`, `expiresAt`, `createdAt`). Sem `fallbackToDestructiveMigration`. Quem recebe não grava essa tabela.
- **Fora deste motor de sync.** O link não entra em `SyncRepositoryImpl`. Vale um link ativo por despesa **no servidor**. Outro aparelho do dono, ao gerar, revoga o anterior no RPC. O Room local só espelha o que este aparelho criou ou leu em `current_expense_share`.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M7.1 — Criar link compartilhável da nota

- **O que:** no detalhe da despesa, o dono logado gera, compartilha e revoga o link de 7 dias.
- **Arquivos:** criar `domain/model/ExpenseShareRules.kt`, `ExpenseShareLink.kt`, `ExpenseShareSnapshot.kt`, `domain/repository/ExpenseShareRepository.kt`, `data/repository/ExpenseShareRepositoryImpl.kt`, entidade/DAO Room, migration SQL, teste pgTAP, `ui/screens/detail` (ação e diálogo); alterar `AppDatabase` (versão 13, `MIGRATION_12_13`), `DatabaseModule`, `RemoteDataSource`, `SupabasePostgrestDataSource`, `RemoteStorageDataSource`, `SupabaseStorageDataSource`, fakes, `strings.xml`, `ExpenseDetailScreen`, `ExpenseDetailViewModel`; schema `13.json`; `supabase/README.md`.
- **Como:**
  1. `ExpenseShareRules` gera o token, calcula `expiresAt`, diz se venceu e valida o alfabeto. Tabela de casos abaixo.
  2. Ícone **Compartilhar** no detalhe, ao lado de editar. Sem sessão, o toque explica que é preciso entrar. Com sessão e dono, abre o diálogo.
  3. Sem link ativo: **Criar link**. Com link ativo: mostra o HTTPS, "Válido até dd/MM/aaaa.", **Compartilhar**, **Copiar** e **Revogar**. Revogar pede confirmação.
  4. Criar: confere dono; envia a despesa se preciso; envia a foto para `shared-receipts/<token>.jpg` se houver arquivo local; chama `create_expense_share` com o instantâneo. Se o RPC falhar depois do upload, apaga o objeto. Grava a linha local.
  5. RPC `create_expense_share(p_expense_id, p_token, p_snapshot)` exige `authenticated`, confere dono e despesa viva, revoga o ativo anterior, insere validade `now() + 7 days`. `revoke_expense_share(p_expense_id)` só o dono. `current_expense_share(p_expense_id)` devolve o ativo do dono ou vazio.
  6. `ACTION_SEND` com o HTTPS. Folha indisponível: "Não foi possível compartilhar o link." O diálogo permanece.
- **Critérios de aceitação:**
  - [ ] O dono gera e revoga o link.
  - [ ] O token é opaco, imprevisível e expira.
  - [ ] Quem não é dono não gera nem revoga.
  - [ ] O link não expõe dados além da nota.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.ExpenseShareRulesTest" --tests "com.oncheck.app.domain.model.ExpenseShareLinkTest" --tests "com.oncheck.app.ui.screens.detail.ExpenseDetailViewModelTest"`. No emulador: gerar, copiar, revogar; visitante e, se houver, segunda conta.
- **Não fazer:** tela de visualização, deep link, importar.
- **Ponto de verificação:** esses testes passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| `expiresAt` | `now = 1_000` | `1_000 + 7 dias` |
| vencido | `now == expiresAt` | vencido |
| ainda válido | `now == expiresAt - 1` | aberto |
| token | 32 bytes fixos no teste | 43 caracteres `[A-Za-z0-9_-]` |
| id da despesa | UUID da nota | o token gerado é outro valor |
| HTTPS | token `abc` | `https://914joseph.github.io/OnCheck/n/?t=abc` |
| esquema | token `abc` | `oncheck://nota?token=abc` |
| outro host | `oncheck://convite?code=AB23CD45` | não é nota |
| token vazio | `oncheck://nota` | inválido |
| alfabeto | token com espaço | inválido |

### M7.2 — Abrir a nota compartilhada por deep link

- **O que:** o link abre a visualização somente leitura, com a foto, sem exigir login.
- **Arquivos:** criar `PendingExpenseShareLink`, `SharedNoteViewModel`, `SharedNoteScreen`, `docs/n/index.html`, `docs/.well-known/assetlinks.json`; alterar `MainActivity`, `AndroidManifest.xml`, `NavGraph.kt`, `Routes.kt`, `RemoteDataSource`, Storage (download sem sessão), `strings.xml`, `docs/AVALIACAO.md`.
- **Como:**
  1. Intent-filters: `oncheck://nota` e `https` host `914joseph.github.io` pathPrefix `/OnCheck/n`. Sem `autoVerify`.
  2. `PendingExpenseShareLink` ignora a mesma URL repetida, como a recuperação de senha. `NotShare` não consome o intent dos outros hosts.
  3. Com link pendente, o `NavHost` navega para `SharedNoteRoute` mesmo a partir de Welcome. A rota **não** está debaixo de `MainRoute`, para o voltar não exigir ter passado pela Home.
  4. `resolve_expense_share(p_token)` : `OPEN` devolve o instantâneo; `EXPIRED`, `REVOKED`, `NOT_FOUND` não devolvem campos da nota. A tela mapeia: inválido "Este link não é válido."; vencido "Este link expirou."; revogado "Este link foi revogado."; rede "Não foi possível abrir a nota compartilhada."
  5. Foto: se o instantâneo diz que há foto, baixa `shared-receipts/<token>.jpg` para o cache e mostra como o detalhe. Falha da foto não esconde o resto: "Não foi possível carregar a foto."
  6. Sem botão de editar ou excluir. Sem navegar para `ExpenseEditRoute`.
- **Critérios de aceitação:**
  - [ ] O link abre a tela de visualização sem login.
  - [ ] A tela mostra só os dados permitidos e a foto.
  - [ ] Link inválido ou expirado tem mensagem.
  - [ ] A navegação não permite editar.
- **Verificação:** testes do parser, do `SharedNoteViewModel` e `assembleDebug`. No emulador: `adb shell am start -a android.intent.action.VIEW -d "oncheck://nota?token=TOKEN"` com o app fechado, em visitante; token inventado; link revogado.
- **Não fazer:** importar (M7.3), `autoVerify`.
- **Ponto de verificação:** os testes da visualização passam antes de seguir.

### M7.3 — Importar a nota compartilhada

- **O que:** na visualização, quem está logado importa uma cópia; o visitante vê o atalho de entrar.
- **Arquivos:** alterar `SharedNoteScreen`, `SharedNoteViewModel`, `ExpenseShareRepository`, `ExpenseRepository` só se faltar um `save` já existente; testes; `docs/AVALIACAO.md` (AV-43 e casos novos).
- **Como:**
  1. Logado: botão **Importar para minhas despesas**. Grava pela `ExpenseRepository.saveExpense` com id novo. Foto: copia o arquivo de cache para `ReceiptPhotoStore.save` com o id novo. Sucesso: "Nota importada." e abre o detalhe da **cópia**.
  2. `SavedStateHandle["importedExpenseId"]` impede segundo insert na recomposição ou no giro.
  3. Visitante: texto e **Entrar**. Depois do login, volta à mesma visualização com o token ainda pendente; não importa sozinho.
  4. Falha: "Não foi possível importar a nota." O botão volta a ficar disponível. A original não é lida de novo para escrita.
  5. Categoria: usa o rótulo do instantâneo; se não houver categoria local com esse rótulo, cai em `ExpenseCategory.OTHER` (ou o equivalente já usado quando a categoria some).
- **Critérios de aceitação:**
  - [ ] A cópia pertence ao usuário logado.
  - [ ] A nota original não é alterada.
  - [ ] Visitante vê o atalho de login.
  - [ ] Erros de importação são tratados.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug`, `./gradlew ktlintCheck`. No emulador: importar logado, conferir a lista e o detalhe da original; visitante vê **Entrar**; girar a tela depois de importar não duplica.
- **Não fazer:** compartilhar imagem (M7.4).
- **Ponto de verificação:** os três comandos passam.

## 5. Fora do escopo

- Compartilhar a foto ou o cartão pelo `FileProvider`: `feat/compartilhar-imagem`.
- Tema, tela de configurações: os outros branches de M7.
- Subir itens e foto pessoal no motor de sync de todas as despesas.
- Página web que renderiza a nota. O AV-43 abre o HTTPS; a visualização da nota é no app.
- Domínio próprio e `autoVerify`. Fica pendente até existir host cuja raiz publique `assetlinks.json`.
- Sincronizar a tabela de links no `SyncRepositoryImpl`.

## 6. Pegadinhas

- Usar o id da despesa como token, ou um código de 8 caracteres como o convite. O token tem 32 bytes.
- `select` em `expenses` para `anon`. A leitura é só o RPC, com instantâneo.
- `downloadAuthenticated` na foto compartilhada: o visitante não tem sessão.
- `autoVerify` no host `github.io` sem o arquivo na raiz: a verificação falha e o critério de "verificado" não se cumpre. Não marque o critério do domínio como feito.
- `MainActivity` já oferece a URL a recuperação e a convite. O parser da nota devolve `NotShare` para os outros hosts.
- Welcome como `startDestination` engole o deep link se a navegação esperar `MainRoute`.
- Importar com o id original mistura a cópia com a nota do dono no mesmo aparelho, depois de **Sair e manter os dados**.
- `createSignedUrl` exige `select` do chamador no objeto; visitante não passa. A policy de `select` para `anon` no objeto do token ativo é o caminho.
- Foto no bucket e RPC que falha: apague o objeto. Revogar também apaga.
- Logcat com a URL inteira. Não chame `Log` com o token.
- Room 13: uma migration só. Não use `fallbackToDestructiveMigration`.
- RPC com `search_path` vazio: qualifique `auth`, `public` e `pg_catalog`. `create` e `revoke` não são para `anon`.
- Instantâneo com itens: quantidade vai como texto decimal, dinheiro em centavos `Long`.
- Categoria personalizada do dono não existe no aparelho de quem importa.

## 7. Commits sugeridos

```text
docs(compartilhar): spec do link da nota          refs #208 #209 #210
feat(compartilhar): criar e revogar link da nota  refs #208
feat(compartilhar): abrir nota por deep link      refs #209
feat(compartilhar): importar nota compartilhada   refs #210
docs(avaliacao): casos do link da nota            refs #208 #209 #210
```

## 8. Para a pessoa revisar

- Detalhe da nota, logado: **Compartilhar**, criar, validade de 7 dias, copiar, folha do sistema, revogar. O HTTPS não contém o id da despesa.
- Visitante no detalhe: pede para entrar e não cria link.
- Sem login, `oncheck://nota?token=…` abre a visualização com valor, data, categoria, itens e foto, sem editar.
- Token inventado, link revogado e, quando der para simular, vencido: mensagem em português, sem dados da nota.
- Logado, **Importar para minhas despesas**: a cópia aparece na lista com outro id; a original permanece. Girar a tela não duplica.
- Visitante na visualização: **Entrar**, sem importar.
- Aplicar a migration no projeto de avaliação (`supabase db push`) antes de testar o link entre aparelhos. Sem isso, o RPC não existe.
