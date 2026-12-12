# ADR 0003 — Entrega do APK para avaliadores

- **Status:** Aceito
- **Data:** 2026-12-03
- **Specs de origem:** `docs/specs/M8/feat-ia-app-check-producao.md`,
  `docs/specs/M8/chore-release.md`, `docs/specs/M8/chore-repositorio-publico.md`

## Contexto

O OnCheck é o projeto de avaliação de uma residência. Ao final, o repositório deixa de ser
privado e passa a ser público, e os avaliadores precisam testar as features nos próprios
celulares Android sem clonar o projeto, configurar Firebase/Supabase ou compilar o app.

Os requisitos que motivam esta decisão:

1. O repositório será público quando o projeto estiver concluído.
2. Os avaliadores instalam e testam o app nos próprios aparelhos.
3. Cada versão de avaliação é publicada como APK, sem exigir que o avaliador clone e rode o
   repositório.

O app usa o Firebase AI Logic para chamar o Gemini. Desde 2 de novembro de 2026, o Firebase
exige App Check para o Firebase AI Logic. O build de release atual não instala provedor de App
Check: `OnCheckApplication` instala o provedor de debug apenas quando o APK é depurável. Um APK
de release, como está hoje, recebe erro de permissão nas chamadas ao Gemini.

## Decisão

1. **Distribuição por GitHub Releases.** Cada versão de avaliação é um APK assinado, publicado
   em GitHub Releases com checksum SHA-256, notas de versão e link para o guia do avaliador.
   Não é necessário publicar na Google Play Store para a avaliação.
2. **App Check com Play Integrity no release.** O build de release usa o provedor Play Integrity;
   o build de debug continua com o provedor de debug. No Firebase App Check, o app é registrado
   como distribuído **exclusivamente fora da Google Play Store**, com:
   - `PLAY_RECOGNIZED` não exigido;
   - `LICENSED` não exigido;
   - integridade do aparelho no nível **Device integrity**;
   - SHA-256 do certificado de assinatura de release registrado.
   A Play Integrity API é vinculada ao mesmo projeto do Firebase no Google Play Console.
3. **Chave de release estável.** O keystore de release é criado uma vez, guardado fora do
   repositório e reutilizado em todas as releases. Trocar a chave quebra a atualização dos
   aparelhos que já instalaram o app e exige novo registro no App Check.
4. **Backend de avaliação dedicado.** Se as features de conta e família forem entregues, o APK
   aponta para um projeto Supabase de avaliação, com RLS, dados fictícios, contas de
   demonstração e monitoramento de disponibilidade. As chaves de serviço nunca entram no APK.
5. **Repositório público com auditoria prévia.** A abertura do repositório é o último passo,
   depois de uma varredura de segredos e dados pessoais, da publicação da política de
   privacidade e da configuração de segurança do GitHub.
6. **Guia e roteiro de teste obrigatórios.** Toda feature entregue precisa de um caso de teste
   executável por uma pessoa sem acesso ao código, em `docs/AVALIACAO.md`.

## Alternativas consideradas

| Alternativa | Por que não foi escolhida |
|---|---|
| Google Play Store (produção ou teste interno) | Exige conta de desenvolvedor, revisão e, no teste interno, que cada avaliador entre com uma conta Google autorizada. Para uma avaliação aberta, o GitHub Releases é direto. |
| Firebase App Distribution | Também exige lista de testadores e login. Não é um download público. |
| Entregar APK de debug | O APK de debug usa o provedor de App Check de debug, que exige registrar cada token no console. Não é reproduzível para avaliadores e não serve como entrega. |
| Desligar o App Check | Deixa o projeto aberto a abuso do Gemini e contraria a exigência do Firebase. Não é uma opção para um repositório público. |
| Proxy próprio para o Gemini | Funciona, mas adiciona um backend com chave de serviço, autenticação e custo. Fica como plano B se a conta do Google Play Console não puder ser usada ou se o Play Integrity falhar nos aparelhos de avaliação. |

## Consequências

- É necessária uma conta de desenvolvedor no Google Play Console, mesmo sem publicar o app na
  loja, para criar o app e vincular a Play Integrity API. A taxa é única; confirmar o valor
  atual no momento da contratação.
- O SHA-256 do certificado de release precisa ser registrado no App Check e mantido junto ao
  keystore. Perder o keystore impede atualizar o app instalado nos aparelhos.
- Emuladores, aparelhos sem Google Play Services, com root ou custom ROM podem não passar no
  Play Integrity. Nesses casos a leitura com IA não funciona; o app deve continuar permitindo
  preencher manualmente (e, quando houver texto de OCR, continuar offline). O guia do avaliador
  vai exigir um celular Android real com Google Play Services.
- O APK de release precisa ser testado em aparelho real, e não só no emulador, antes de cada
  publicação.
- O projeto Firebase e o backend Supabase de avaliação têm cotas gratuitas. O plano inclui
  alertas, limite de uso e um check de disponibilidade para evitar pausa por inatividade.
- O repositório público expõe o código, o histórico e os arquivos de configuração do Firebase.
  A chave do Firebase em `google-services.json` é um identificador público, não um segredo, mas
  precisa de restrição de API e App Check enforced. Qualquer segredo real encontrado no
  histórico deve ser rotacionado antes da abertura.
- A política de privacidade passa a ser documentação obrigatória, porque o app envia imagem ou
  texto do recibo ao Google e, se as contas forem entregues, dados ao Supabase.

## Validação

A decisão é considerada comprovada somente quando:

1. Um APK de release assinado, baixado de um GitHub Release, instala em um celular Android real
   com Google Play Services.
2. Uma leitura de recibo nesse APK chama o Gemini com sucesso, com App Check enforced.
3. O Firebase App Check mostra requisições verificadas do app.
4. O fluxo de erro e o preenchimento manual funcionam em um aparelho ou emulador que não passa
   no Play Integrity.

As tarefas M8.11 a M8.13, M8.14 a M8.16 e M8.20 a M8.21 cobrem essa validação. Se o Play
Integrity não puder ser usado, reabrir esta decisão e avaliar o proxy no Supabase antes de
publicar a release.

**Execução em 2026-12-12:** a M8.12 foi antecipada, fora da ordem do roadmap, porque a leitura com
IA é a feature principal e a entrega é no mesmo dia. O estado de cada critério, a digital do
certificado de release e o que só a pessoa consegue fazer estão em
[`evidencias/app-check-release.md`](../evidencias/app-check-release.md). Os itens 1 a 3 acima
continuam pendentes da prova em celular real.

## Referências

- Firebase App Check com Play Integrity, incluindo distribuição fora da Play Store:
  <https://firebase.google.com/docs/app-check/android/play-integrity-provider>
- App Check para Firebase AI Logic:
  <https://firebase.google.com/docs/ai-logic/app-check>
- Vereditos da Play Integrity API:
  <https://developer.android.com/google/play/integrity/verdicts>
- GitHub Releases:
  <https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases>
