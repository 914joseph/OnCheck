# Evidência — App Check com Play Integrity no APK de release

Tarefa M8.12 (issue #117) do branch `feat/ia/app-check-producao`. Última atualização: 2026-12-12.

## Por que foi antecipada

Em 2026-12-12 a pessoa testou o APK de release 0.2.2 no emulador e viu "Não foi possível analisar o
recibo.". O Firebase AI Logic exige App Check, o build de release usa Play Integrity, e a Play
Integrity API ainda não estava vinculada ao projeto do Firebase. A leitura com IA é a feature
principal do OnCheck e a entrega é no mesmo dia, então a M8.12 foi feita fora da ordem do roadmap,
que ainda está em M4.6. A decisão do ADR 0003 não mudou: continua sendo Play Integrity no release.

Enquanto a configuração não existe, o branch `fix/scanner-fallback-local` garante que o app não
fique sem leitura: se a IA falhar por qualquer motivo, os campos vêm do OCR feito no próprio
aparelho, com aviso para conferir.

## Identidade do APK de release

Conferida com `apksigner verify --print-certs` nos APKs de release 0.2.0, 0.2.1 e 0.2.2, assinados
nesta máquina com o keystore de release guardado fora do repositório. Os três trazem o mesmo
certificado:

| Item | Valor |
|---|---|
| Certificado | `CN=OnCheck, OU=OnCheck, O=OnCheck, L=Sao Paulo, ST=SP, C=BR` |
| SHA-256 | `13a890763edecdb986537f251228b97244c62717ed1dda91d25e29332e3d63ef` |
| SHA-1 | `8fb664d5b22e48f1ed45201ef8430aa2df1eea7e` |
| Projeto Firebase | `oncheck-7be6f` (número `308201183599`) |
| App Android | `com.oncheck.app` (`1:308201183599:android:1f0cb5819d30d8fb5db09a`) |

A impressão digital só vale para o APK de avaliação se ele for assinado por esse mesmo keystore. Um
keystore novo, por exemplo um criado só para o CI, tem outra impressão digital e precisa ser o
registrado no Firebase.

## Estado antes da configuração

Emulador `Medium_Phone_API_37.0`, APK de release 0.2.2, internet ligada, 2026-12-12 pela manhã. O
app mostrou "Não foi possível analisar o recibo." e o log mostrou, nesta ordem, o Play Core pedindo
o atestado de integridade para o projeto e o App Check recebendo `403` com `App attestation
failed.` O log bruto não foi guardado; o que ficou registrado é o texto do erro.

O Play Integrity emite o atestado, mas o Firebase o recusa na troca, então a chamada ao Gemini
nunca acontece. É o mesmo código de erro que o build de debug dá quando o token de debug não está
registrado.

Log do release 0.2.3 no emulador, em 2026-12-12 às 13:42, com internet ligada e com o nonce
removido. `b52` e `w40` são nomes de classe encurtados pelo R8:

```text
PlayCore: IntegrityService : requestIntegrityToken(IntegrityTokenRequest{nonce=<removido>, cloudProjectNumber=308201183599, network=null})
Finsky  : requestIntegrityToken() finished for com.oncheck.app.
b52     : Error obtaining AppCheck token
b52     : w40: Error returned from API. code: 403 body: App attestation failed.
GeminiReceiptAnalyzer: Análise por IA falhou: ServerException (DESCONHECIDO)
```

## O que só a pessoa consegue fazer

Os nomes de menu abaixo são os da documentação do Firebase de 2026-10-13.

1. **Google Play Console:** selecionar o app `com.oncheck.app` e, em **Release → App integrity →
   Play Integrity API**, usar **Link Cloud project** com o projeto `oncheck-7be6f`. É preciso ser
   Owner do projeto no Firebase; pertencer a um grupo com esse papel não basta. O passo exige conta
   de desenvolvedor verificada.
2. **Console do Firebase, Security → App Check → aba Apps:** registrar o app Android com o provedor
   Play Integrity, informando o SHA-256 acima.
3. **Nas configurações avançadas desse app, na mesma aba Apps:** `PLAY_RECOGNIZED` não exigido,
   `LICENSED` não exigido e integridade mínima do aparelho em **Device integrity**. Não existe um
   botão "exclusivamente fora do Google Play": esse é o nome da linha correspondente na tabela da
   documentação, e o console expõe as três opções separadas. Com o padrão, `PLAY_RECOGNIZED` é
   exigido e app instalado fora da loja é sempre recusado.
4. **Security → App Check → aba APIs:** a linha "Firebase AI Logic" deve mostrar **Enforced**. Desde
   2026-11-02 o Firebase impõe o App Check em todos os projetos; só é preciso mexer se aparecer
   "Unenforced".
5. Instalar o APK de release em dois celulares reais com Google Play Services e escanear um recibo
   fictício em cada um.

Emulador não passa no atestado real: nele a IA continua recusada e o app cai na leitura local. Para
desenvolvimento, o build de debug usa o provedor de debug.

## Situação em 2026-12-12

| Passo | Estado |
|---|---|
| Conta de desenvolvedor no Google Play Console | Criada; a verificação de identidade estava em andamento e pode levar dias. |
| Vincular o projeto na Play Integrity API | Bloqueado até a verificação terminar. |
| Impressão digital no app `com.oncheck.app` | SHA-1 e SHA-256 adicionados pela pessoa. |
| Registro do app no App Check com Play Integrity | Não confirmado. A documentação põe esse registro depois da vinculação. |
| Firebase AI Logic Enforced | Não conferido; a imposição é automática desde 2026-11-02. |

Enquanto a vinculação não existe, o APK de release continua sem a IA e usa a leitura local. Os
passos 1 a 4 são configuração do lado do servidor: o APK assinado não precisa ser reconstruído
quando eles forem feitos.

## Resultado dos critérios de aceitação da M8.12

| Critério | Estado | Evidência |
|---|---|---|
| Um APK de release assinado, instalado fora da Play Store, completa a leitura com IA em dois celulares reais. | ⏳ Pendente | Depende dos passos 1 a 5 acima; o passo 1 está bloqueado pela verificação da conta. |
| O App Check mostra requisições verificadas do app e nenhum 403 de atestação nos testes. | ⏳ Pendente | Depende do painel do App Check depois da configuração. |
| Emulador ou aparelho sem GMS exibe erro compreensível e permite preencher manualmente. | ✅ Em emulador | Com texto legível, a revisão abre com os campos lidos no aparelho e o aviso de que a IA não analisou; sem texto legível, aparece "Não foi possível ler a nota automaticamente" e "Preencher manualmente" abre o formulário. Capturas locais `capturas/fix-scanner-fallback-local/90-*`, `91-*` (release 0.2.2) e `13-*`, `14-*`, `18-*`, `19-*` (build de debug). Aparelho sem GMS não foi testado. |
| O SHA-256 registrado é o mesmo do certificado do APK, conferido com `apksigner verify --print-certs`. | ⏳ Pendente | O certificado do APK está na tabela acima; o registro no App Check é o passo 2. |
| A evidência está versionada, sem dados pessoais, token ou recibo real. | ✅ | Este arquivo: só a digital do certificado público e o identificador do projeto. |

## Release 0.2.3

| Item | Valor |
|---|---|
| Commit | `638eb36`, no branch `fix/scanner-fallback-local` |
| versionName / versionCode | `0.2.3` / `203` |
| SHA-256 do APK | `f89ea5a716ad9865f7c4a8f8373bb4bb2a5fa7081273721e9f23316bdeb2c27e` |
| Assinatura | esquema v2, certificado da tabela acima, conferido com `apksigner verify --print-certs` |
| Build | `./gradlew :app:assembleRelease -Poncheck.versionName=0.2.3 -Poncheck.versionCode=203` |

É um build de teste do branch, não uma GitHub Release: a tag só sai da `main`, depois do merge. Ele
traz a leitura local quando a IA falha e as logos da versão 2.

Conferido em um emulador temporário (API 37, sem conta Google), em 2026-12-12:

| Caso | Resultado | Captura local em `capturas/fix-scanner-fallback-local/` |
|---|---|---|
| Instala e abre | ✅ | `41-release-0.2.3-splash-claro.png`, `42-release-0.2.3-home.png` |
| Ícone do lançador | ✅ símbolo novo | `43-release-0.2.3-icone-infos-claro.png` |
| IA recusada com internet, recibo legível | ✅ revisão com os campos lidos no aparelho e o aviso | `44-*`, `45-*` |
| Despesa salva a partir da leitura local | ✅ | `46-*` |
| Foto sem texto | ✅ mensagem, "Tentar novamente" e "Preencher manualmente" | `47-*`, `48-*` |
| Modo avião, recibo legível | ✅ leitura local com o aviso | `49-*` |
| Leitura com IA | ⏳ recusada no emulador, como esperado | — |

Não testados nesse APK: celular real, API 26 e 27, e tema escuro do ícone e da splash, conferidos só
no build de debug.

## Preencher depois da prova em aparelho real

| Data | Modelo | API | Versão do app | Resultado |
|---|---|---|---|---|
| | | | | |
| | | | | |

Se o Play Integrity não puder ser usado no prazo, o ADR 0003 manda reabrir a decisão e avaliar o
proxy no Supabase antes de publicar a release.
