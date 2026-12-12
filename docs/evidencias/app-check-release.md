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

## O que só a pessoa consegue fazer

1. **Google Play Console:** criar o app `com.oncheck.app` (não precisa publicar) e, em
   **Release → Integridade do app → Play Integrity API**, vincular o projeto `oncheck-7be6f`. É
   preciso ser Owner do projeto no Firebase.
2. **Console do Firebase:** em **Configurações do projeto → Gerais → Seus apps → app Android**,
   adicionar a impressão SHA-256 acima.
3. **Console do Firebase, App Check → Apps → app Android → Play Integrity:** distribuição
   **exclusivamente fora do Google Play** (`PLAY_RECOGNIZED` e `LICENSED` não exigidos), integridade
   do aparelho em **Device integrity**. Com o padrão, `PLAY_RECOGNIZED` continua exigido e app
   instalado fora da loja é sempre recusado.
4. Conferir que o Firebase AI Logic está com a imposição do App Check ligada.
5. Instalar o APK de release em dois celulares reais com Google Play Services e escanear um recibo
   fictício em cada um.

Emulador não passa no atestado real: nele a IA continua recusada e o app cai na leitura local. Para
desenvolvimento, o build de debug usa o provedor de debug.

## Resultado dos critérios de aceitação da M8.12

| Critério | Estado | Evidência |
|---|---|---|
| Um APK de release assinado, instalado fora da Play Store, completa a leitura com IA em dois celulares reais. | ⏳ Pendente | Depende dos passos 1 a 5 acima, que são da pessoa. |
| O App Check mostra requisições verificadas do app e nenhum 403 de atestação nos testes. | ⏳ Pendente | Depende do painel do App Check depois da configuração. |
| Emulador ou aparelho sem GMS exibe erro compreensível e permite preencher manualmente. | ✅ Em emulador | Com texto legível, a revisão abre com os campos lidos no aparelho e o aviso de que a IA não analisou; sem texto legível, aparece "Não foi possível ler a nota automaticamente" e "Preencher manualmente" abre o formulário. Capturas locais `capturas/fix-scanner-fallback-local/90-*`, `91-*` (release 0.2.2) e `13-*`, `14-*`, `18-*`, `19-*` (build de debug). Aparelho sem GMS não foi testado. |
| O SHA-256 registrado é o mesmo do certificado do APK, conferido com `apksigner verify --print-certs`. | ⏳ Pendente | O certificado do APK está na tabela acima; o registro no Firebase é o passo 2. |
| A evidência está versionada, sem dados pessoais, token ou recibo real. | ✅ | Este arquivo: só a digital do certificado público e o identificador do projeto. |

## Preencher depois da prova em aparelho real

| Data | Modelo | API | Versão do app | Resultado |
|---|---|---|---|---|
| | | | | |
| | | | | |

Se o Play Integrity não puder ser usado no prazo, o ADR 0003 manda reabrir a decisão e avaliar o
proxy no Supabase antes de publicar a release.
