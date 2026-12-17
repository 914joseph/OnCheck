# Spec — `fix/contas/nome-e-foto-google`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho P |
| Depende de | `feat/contas/perfil` e `feat/contas/login-google` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.34 (#258) |
| Adequado para | ZCode com a pessoa no loop. O código e os testes cabem no agente; conferir nome e foto de verdade exige uma conta Google no aparelho ou emulador. |

## 1. Resultado esperado

Conta com Google vinculado abre o Perfil com o nome e a foto dessa conta quando cada um ainda não foi salvo. O que a pessoa já editou permanece. Conta só com e-mail continua em "Sem nome" e no ícone de pessoa até ela editar.

## 2. Contexto

O roadmap (M4.34) pede para copiar nome e foto do Google só enquanto o perfil não tem valor salvo. Hoje quem entra com Google, ou vincula o Google, vê "Sem nome" e o ícone de pessoa: `display_name` e `avatar_path` nascem vazios, e o seletor descarta o que veio na credencial.

**Leia antes de começar** (nesta ordem):

1. `data/remote/CredentialManagerGoogleIdTokenRequester.kt`: `GoogleIdTokenCredential` tem `displayName` e `profilePictureUri`, mas `request()` devolve só o token.
2. `data/remote/SupabaseAuthDataSource.kt`: `signInWith(IDToken)` e `linkIdentityWithIdToken` seguidos de `retrieveUserForCurrentSession`. A sessão fica com `UserInfo.identities`.
3. `data/repository/ProfileRepositoryImpl.kt` e `domain/validation/ProfileName.kt`: nome e foto são colunas separadas; foto nova é JPEG em `avatars/<uid>/<uuid>.jpg`, no máximo 512 px e 400 KB.
4. `ui/screens/profile/ProfileViewModel.kt`: a leitura do perfil só recomeça quando o `userId` muda. Vincular o Google não troca o `userId`.
5. `docs/ROADMAP.md` (M4.34) e a issue #258.

**Estado atual:** o Perfil lê `public.profiles`. Sem `display_name`, ou com texto em branco, a tela mostra "Sem nome". Sem `avatar_path`, mostra o ícone de pessoa. Nada lê a identidade Google.

**Fonte confirmada, sem inventar campo:** o GoTrue, em `parseGoogleIDToken`, copia o claim `name` para `name` e `full_name`, e o claim `picture` para `picture` e `avatar_url`, na `identity_data` da identidade `google`. Isso vale para entrar com o ID token e para vincular. `user_metadata` não serve: numa conta que nasceu com e-mail, o Google entra só na identidade, e `user_metadata` é editável pela pessoa. A credencial do seletor tem os mesmos dados, mas só existe naquele toque; a identidade continua na sessão depois de fechar o app.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **O valor salvo é o do perfil.** Nome em `profiles.display_name`, foto em `profiles.avatar_path` com JPEG no bucket `avatars`. A tela não aponta para o endereço do Google.
- **Cada campo é independente.** Nome vazio não apaga foto, e foto vazia não apaga nome. Falha de um não desfaz o outro.
- **Vazio não é edição.** `display_name` nulo ou em branco, e `avatar_path` nulo ou em branco, ainda podem ser preenchidos. Qualquer outro valor já gravado fica como está, mesmo que seja diferente do Google.
- **Sem Google, nada muda.** Sem identidade `google`, a leitura do perfil é a de hoje. Desvincular não apaga o que já foi copiado.
- **Sem dado no Google, o placeholder continua.** Sem nome utilizável, "Sem nome". Sem foto utilizável, o ícone de pessoa. A leitura do perfil não vira erro por causa disso.
- **A pessoa não é avisada.** Não há texto novo. O Perfil só passa a mostrar o valor.
- **Não acompanhar mudança lá no Google.** A cópia acontece enquanto o campo está vazio. Nome ou foto que o Google mudar depois não substituem o que já foi salvo.

## 4. Tarefas

### M4.34 — Preencher nome e foto do perfil com a conta Google

- **O que:** ao ler o perfil, e de novo ao vincular o Google, gravar o nome e a foto da identidade Google em cada campo que ainda estiver vazio.
- **Arquivos:**
  - criar `domain/model/GoogleAccountProfile.kt`, `domain/repository/GoogleAvatarFetcher.kt`, `data/remote/GoogleIdentityProfile.kt`, `data/remote/GoogleAvatarFetcherImpl.kt`;
  - alterar `RemoteAuthDataSource`, `SupabaseAuthDataSource`, `ProfileRepository`, `ProfileRepositoryImpl`, `ProfileViewModel`, `RemoteModule`;
  - testes do parser, da identidade, do repositório, do ViewModel e da codificação da foto;
  - `docs/AVALIACAO.md`.
- **Como:**
  1. `RemoteAuthDataSource.googleAccountProfile()` lê a identidade `provider == "google"` da sessão já carregada. Não chama a rede. Sem essa identidade, devolve `null`. Com ela, lê só `identity_data`: nome é `name`, e se esse vier vazio, `full_name`; foto é `picture`, e se essa vier vazia, `avatar_url`. Outros tipos que não sejam texto são ignorados.
  2. O nome passa por `trim`. Vazio não preenche. Acima de 60 caracteres, fica nos 60 primeiros (a mesma contagem de `ProfileName`). Se o corte partir um par substituto, o último caractere sai. O que sobrar ainda precisa passar em `ProfileName.validate`. A foto só segue se for uma URL absoluta `https`, com host e sem usuário na URL.
  3. `ProfileRepository.load()` busca a linha e, se houver perfil Google, grava só o campo vazio. Antes de cada gravação, lê a linha de novo: se o campo deixou de estar vazio, não escreve. Nome e foto usam as mesmas chamadas de hoje (`insert` só quando não há linha; `update` de uma coluna não manda a outra como nulo). A foto segue a ordem já usada: sobe o JPEG novo, grava `avatar_path`, e só então apagaria um caminho antigo — neste caminho o antigo está vazio, então não há o que apagar. Falha no meio apaga o objeto novo.
  4. A foto do Google é baixada no aparelho, no máximo 2 MB, com no máximo 3 redirecionamentos e cada um ainda em `https`. A imagem é amostrada, recortada no centro (`pan` 0,5) e comprimida como o avatar escolhido na galeria: JPEG, lado de no máximo 512 px, no máximo 400 KB. URL recusada, rede, HTTP que não seja 200 ou imagem ilegível viram foto ausente. Não entram em log.
  5. Falha ao copiar não falha a leitura: o Perfil abre com o que já estava salvo e o placeholder no resto. `CancellationException` continua subindo. A próxima abertura tenta de novo o campo que ficou vazio.
  6. Vincular o Google não muda o `userId`, então o ViewModel pede `load()` outra vez e publica o `Ready` novo junto com "Conta Google vinculada.". Não passa por "Carregando perfil…" se a leitura nova concluir. Se ela falhar e a tela ainda não tinha um perfil pronto, mostra a falha com "Tentar novamente"; o vínculo em si não é desfeito.
- **Critérios de aceitação:**
  - [ ] Conta que entra com Google e ainda não tem nome salvo mostra no Perfil o nome da conta Google, e não "Sem nome".
  - [ ] A mesma conta, se o Google tiver foto e o perfil ainda não tiver, mostra essa foto no lugar do ícone de pessoa.
  - [ ] Vincular o Google a uma conta que ainda não tem nome nem foto também preenche os dois.
  - [ ] Nome e foto são independentes: falta de um no Google não apaga o outro no perfil.
  - [ ] Nome ou foto que a pessoa já editou não é substituído pelo do Google.
  - [ ] Conta só com e-mail, sem Google, continua sem nome e sem foto até a pessoa editar.
  - [ ] Se a conta Google não tiver nome, o Perfil continua em "Sem nome". Se não tiver foto, continua o ícone de pessoa.
  - [ ] Nome e foto preenchidos continuam depois de fechar e abrir o app.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No aparelho ou emulador: entrar com Google e abrir o Perfil; vincular o Google numa conta de e-mail sem nome e sem foto; repetir com nome ou foto já editados, com uma conta Google sem foto e com uma conta só de e-mail; fechar e abrir o app.
- **Não fazer:** ler `user_metadata`. Não exibir o endereço do Google direto na tela. Não criar senha para conta só Google. Não mudar o texto "Sem nome" nem o ícone de pessoa.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Atualizar o perfil quando a pessoa mudar nome ou foto no Google depois que o campo já foi salvo.
- Apagar nome ou foto do app ao desvincular o Google.
- Trocar o placeholder "Sem nome" ou o ícone de pessoa: já definidos em `feat/contas/perfil`.
- Criar senha para conta só Google: `feat/contas/gerenciar-conta`.

## 6. Pegadinhas

- `user_metadata` numa conta de e-mail não recebe o nome do Google no vínculo. A cópia tem de sair da identidade `google`.
- `runCatching` engole `CancellationException`. A cópia relança o cancelamento e só engole falha de rede, de imagem ou de gravação.
- A policy do bucket não tem `update`. A foto copiada também é um `<uid>/<uuid>.jpg` novo, com `upsert = false`.
- Gravar o nome e a foto no mesmo `update` mandaria nulo no campo que a pessoa já editou. São duas escritas, cada uma relendo a linha antes.
- O endereço do Google não entra em log, exceção ou caminho de arquivo. O e-mail também não.
- Nome com mais de 60 caracteres estoura a validação do editor se for salvo inteiro. O corte acontece antes de gravar.

## 7. Commits sugeridos

```text
feat(perfil): preencher nome e foto vazios com a conta Google        refs #258
```

A spec e o caso do roteiro vão no mesmo commit: sem eles o comportamento novo não fica documentado.

## 8. Para a pessoa revisar

- Entrar com Google numa conta nova e abrir o Perfil: o nome da conta Google no lugar de "Sem nome" e, se essa conta tiver foto, a foto no círculo. Fechar e abrir o app mantém os dois.
- Conta só com e-mail, sem vincular: continua "Sem nome" e o ícone de pessoa.
- Vincular o Google numa conta de e-mail sem nome e sem foto: os dois aparecem sem sair da tela, e o aviso "Conta Google vinculada." continua.
- Editar o nome antes, com a foto ainda vazia, e vincular ou reabrir: o nome editado fica; a foto do Google entra. O inverso também: foto escolhida na galeria fica, e só o nome vazio é preenchido.
- Conta Google sem foto de perfil: nome preenchido e o ícone de pessoa. Sem nome no Google: "Sem nome" e a foto, se houver.
- O emulador precisa de Google Play e de uma conta Google. Sem o Web Client ID, o seletor nem abre e este roteiro fica pendente.
