# Spec — `fix/contas/cache-perfil`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho P |
| Depende de | `feat/contas/perfil` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.35 (#288) |
| Adequado para | ZCode com a pessoa no loop. O código e os testes cabem no agente; fechar o app, o modo avião e a troca de conta precisam de conferência no aparelho ou emulador. |

## 1. Resultado esperado

Ao reabrir o app, o Perfil mostra na hora o nome e a foto já conhecidos desta conta. A leitura remota continua e atualiza a tela se a nuvem mudou. Sem rede, esses dois dados permanecem. Troca de conta, saída, exclusão e visitante não mostram o perfil de outra pessoa.

## 2. Contexto

O roadmap (M4.35) pede cache só de exibição. Hoje o nome e a foto existem só na memória do `ProfileViewModel`. Cada abertura espera a sessão e depois baixa de novo `profiles` e o JPEG de `avatars`. A spec de M4.20 proíbe gravar o perfil no Room; isso não impede uma cópia local para abrir a tela.

**Leia antes de começar** (nesta ordem):

1. `ui/screens/profile/ProfileViewModel.kt` e `ProfileScreen.kt`: `startLoad` zera o perfil; `Session.Loading` hoje esconde o conteúdo logado.
2. `data/repository/ProfileRepositoryImpl.kt`: `load()` busca a linha e o JPEG; a nuvem é a fonte.
3. `data/local/FamilyPhotoStoreImpl.kt`: JPEG em `filesDir`, fora do Room e fora de `cacheDir`.
4. `data/repository/AccountRepositoryImpl.kt` e `ProfileViewModel.signOut`: saída e exclusão já limpam dados locais.
5. `docs/specs/M4/feat-contas-perfil.md`, `docs/ROADMAP.md` (M4.35) e a issue #288.

**Estado atual:** depois da splash, o Perfil autenticado publica `ProfileDetails.Loading` e só então mostra nome e foto. Sem rede, a falha esconde os dois. Trocar de `userId` já evita piscar a conta anterior. Sair e excluir não apagam cópia de perfil porque ela não existe.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **A nuvem continua sendo a fonte.** `public.profiles` e o bucket `avatars`. O Room não ganha tabela nem coluna de perfil.
- **A cópia é só cache de exibição.** Nome e JPEG desta conta, em `filesDir/profile-display/`, com o `userId` dono. `cacheDir` não serve: o sistema pode apagá-lo. DataStore não guarda o JPEG.
- **Uma conta por vez.** A pasta guarda no máximo o perfil da última leitura bem-sucedida. `read(userId)` devolve `null` se o dono for outro.
- **A leitura remota segue acontecendo.** Cache na tela não dispensa `load()`. Sucesso substitui o que estava na tela e regrava a cópia. Nome ou foto novos na nuvem aparecem em seguida.
- **Sem cache, o comportamento de hoje permanece.** Sem cópia desta conta, continua "Carregando perfil…" e, na falha, o erro com "Tentar novamente".
- **Com cache desta conta, a falha não esconde nome e foto.** A tela permanece em `Ready` com a cópia. Sem rede, não fica só em "Carregando perfil…" nem no erro que apaga os dois.
- **`Session.Loading` não é saída da conta.** Enquanto a sessão ainda está sendo lida, não apague a cópia e não trate a conta como ausente. Se a cópia for da conta que reabrir, nome e foto podem aparecer nesse intervalo. Cópia de outra conta não aparece.
- **Troca de conta zera a tela antes de qualquer leitura.** O nome e a foto da conta anterior saem no mesmo instante. A cópia da conta nova só entra se o `userId` bater.
- **Sair e excluir apagam a cópia.** Vale para "Sair e manter" e "Sair e apagar". Visitante não vê nome nem foto de conta anterior. `Session.Loading` no arranque não apaga a cópia.
- **Sem texto novo.** "Sem nome", o ícone de pessoa e as mensagens atuais ficam como estão.

## 4. Tarefas

### M4.35 — Mostrar na hora o nome e a foto já conhecidos

- **O que:** gravar no aparelho o nome e a foto da conta aberta, mostrá-los ao abrir o Perfil e atualizar quando a leitura remota voltar.
- **Arquivos:**
  - criar `domain/repository/ProfileDisplayCache.kt`, `data/local/ProfileDisplayCacheImpl.kt`;
  - alterar `ProfileRepository`, `ProfileRepositoryImpl`, `ProfileViewModel`, `ProfileScreen`, `AccountRepositoryImpl`, `DatabaseModule`;
  - testes do cache, do repositório, do ViewModel e da exclusão de conta;
  - `docs/AVALIACAO.md`.
- **Como:**
  1. `ProfileDisplayCache` com `read(userId)`, `write(userId, profile)` e `clear()`. A implementação usa `filesDir/profile-display/`: arquivo do dono, arquivo do nome (ausente = nome nulo) e `avatar.jpg` (ausente = sem foto). Escrita atômica com arquivo temporário. `userId` em branco ou com `/` ou `\` é recusado. JPEG acima de `ProfilePhoto.MAX_BYTES` na leitura vira foto ausente. Falha de disco na escrita não derruba a leitura remota; `CancellationException` sobe.
  2. `ProfileRepository.cachedDisplay()` lê a cópia do `currentUserId()`. `clearCachedDisplay()` apaga a pasta. `load()`, `updateDisplayName` e `updateAvatar` regravam a cópia depois do sucesso remoto. `load()` continua indo à nuvem sempre.
  3. `startLoad(userId)` publica `Loading` na troca de conta, lê o cache desse `userId` e, se houver, publica `Ready` antes de `load()`. Sucesso remoto publica o valor novo. Falha com `Ready` já na tela mantém esse `Ready`. Falha sem `Ready` vira `Failed`.
  4. No `collect` da sessão: `Loading` não zera `ownerId` nem `details` e não chama `clear`. Se houver cópia gravada, publica `Ready` com ela, porque a splash abre a Home depois de 5 s mesmo com a sessão ainda em `Initializing`. `Authenticated` com o mesmo `userId` não relê. `Guest` e `Undecided` cancelam a leitura, zeram a tela e apagam a cópia. Se a conta que abrir não for a dona da cópia, `startLoad` tira esse `Ready` antes da leitura remota.
  5. `ProfileScreen`: `Session.Loading` com `details` `Ready` mostra nome e foto, sem os botões de editar. Sem `Ready`, continua o indicador e "Carregando…".
  6. `signOut` apaga a cópia depois de a sessão encerrar. `AccountRepositoryImpl.deleteAccount` apaga a cópia no bloco local depois da exclusão no servidor, mesmo que a limpeza do Room falhe. Falha antes da RPC não apaga a cópia.
  7. Testes, no mínimo:

     | Caso | Entrada | Saída |
     |---|---|---|
     | cache da mesma conta | `write(u1)` e `read(u1)` | nome e JPEG gravados |
     | cache de outra conta | `write(u1)` e `read(u2)` | `null` |
     | `clear` | depois de gravar | `read` devolve `null` |
     | `load` grava | leitura remota ok | `cachedDisplay` igual ao retorno |
     | falha de `load` | rede cai depois de já haver cache | cache anterior permanece |
     | reabrir com cache | cache pronto, `load` ainda pendente | `Ready` com o cache, sem esperar |
     | nuvem mudou | cache "Ana", remoto "Bia" | tela passa a "Bia" |
     | sem rede com cache | `load` falha, cache presente | `Ready` com o cache, não `Failed` |
     | sem rede sem cache | `load` falha, cache vazio | `Failed` como hoje |
     | troca de conta | u1 visível, sessão vira u2 | `Loading` sem o nome de u1 |
     | `Session.Loading` | `Ready` de u1, sessão volta a `Loading` | continua `Ready` de u1 |
     | visitante | sessão `Guest` | sem nome nem foto; cache apagado |
     | sair | `signOut` | cache apagado |
     | excluir conta | exclusão ok | cache apagado |
     | exclusão recusada | senha errada | cache permanece |

- **Critérios de aceitação:**
  - [ ] Fechar e abrir o app mostra na hora o nome e a foto desta conta, sem esperar o download.
  - [ ] A leitura remota segue acontecendo. Se o nome ou a foto mudaram na nuvem, a tela passa a mostrar o valor novo.
  - [ ] Sem rede, o Perfil continua com o nome e a foto desta conta em vez de ficar só em "Carregando perfil…" ou no erro que esconde os dois.
  - [ ] Trocar de conta não mostra o nome nem a foto da conta anterior, nem por um instante.
  - [ ] Sair da conta e excluir a conta apagam essa cópia local.
  - [ ] Visitante não vê nome nem foto de uma conta anterior.
  - [ ] O Room não vira fonte do perfil. `public.profiles` e o bucket `avatars` continuam sendo a fonte.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No aparelho ou emulador: abrir o Perfil, sair do app, abrir de novo e ver nome e foto já presentes; repetir em modo avião; entrar com outra conta e conferir que a anterior não aparece; sair e entrar como visitante.
- **Não fazer:** gravar o perfil no Room. Não cachear despesas, famílias nem o indicador de sincronização. Não mudar "Sem nome" nem o ícone de pessoa. Não atualizar o perfil quando o Google mudar depois de o campo já estar salvo (M4.34).
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Cache de despesas, da lista de famílias ou do indicador de sincronização.
- Mudar o texto "Sem nome" ou o ícone de pessoa.
- Atualizar o perfil quando a pessoa mudar o nome no Google depois que o campo já foi salvo: `fix/contas/nome-e-foto-google` (M4.34).
- Guardar o perfil no Room: continua proibido pela spec de M4.20.

## 6. Pegadinhas

- `startLoad` hoje zera o perfil ao trocar o `userId`. A troca continua zerando. O cache da conta nova só entra depois desse zero, e só se o `userId` bater.
- Tratar `Session.Loading` como conta ausente apaga o estado na abertura e, se o `clear` vier junto, apaga a cópia em todo arranque. `Loading` não é `Guest`.
- `stateIn` começa com `Session.Loading`. A tela não pode voltar ao placeholder nesse primeiro quadro se o cache já estiver em `Ready` desta conta.
- `runCatching` engole `CancellationException`. Disco e rede relançam o cancelamento.
- A foto exibida continua sendo `ByteArray`. Não troque por URL com cache do Coil.
- Não use `cacheDir` para a cópia. O `AvatarEncoder` só usa o cache como arquivo temporário do recorte.
- Não imprima e-mail, `userId` ou caminho da foto em log.

## 7. Commits sugeridos

```text
docs(perfil): spec do cache local de nome e foto        refs #288
feat(perfil): cache local do nome e da foto            refs #288
docs(avaliacao): caso do cache do perfil               refs #288
```

A spec entra antes do código. O caso do roteiro pode ir no mesmo commit da implementação.

## 8. Para a pessoa revisar

- Abrir o Perfil com nome e foto, fechar o app por completo e abrir de novo: os dois já estão lá, sem ficar em "Carregando perfil…".
- Com o cache já gravado, ativar o modo avião, fechar e abrir: nome e foto continuam; o cartão de sincronização pode falhar à parte.
- Trocar o nome na nuvem (ou noutro aparelho), abrir o Perfil: primeiro o valor antigo, depois o novo.
- Sair e entrar com outra conta: em nenhum momento aparece o nome ou a foto da primeira.
- Sair, ficar visitante: selo de visitante, sem nome nem foto da conta.
- Sem cache (primeira abertura depois de instalar ou depois de sair): o carregamento e o erro de hoje continuam iguais.
