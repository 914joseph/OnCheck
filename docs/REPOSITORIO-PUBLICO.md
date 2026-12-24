# Preparação do repositório público

O repositório do OnCheck está público. Este documento continua sendo o checklist de quem
mantém o repositório aberto. Visibilidade, conta do Google Play, política de privacidade e
decisões de licença passam pela pessoa responsável.

A evidência da auditoria de 24/12/2026 está em
[`evidencias/repositorio-publico.md`](evidencias/repositorio-publico.md).

## 1. O que muda quando o repositório fica público

- Todo o histórico de commits, branches, tags, issues, PRs e comentários fica legível.
- Logs e artifacts do GitHub Actions ficam legíveis. Secrets são mascarados, mas qualquer valor
  impresso por engano em um log é exposto.
- O código, as configurações do Firebase e os links internos passam a ser indexáveis.
- Qualquer pessoa pode clonar, abrir issues e tentar explorar o backend e as chaves públicas.
- A licença e a política de privacidade precisam estar claras antes da virada.
- O README vira a porta de entrada dos avaliadores, não só de quem desenvolve.

## 2. Auditoria de segredos e dados pessoais

Faça a varredura em todo o histórico, não apenas no último commit:

```shell
gitleaks detect --source . --log-opts="--all"
trufflehog git file://. --only-verified
git log --all --name-only --pretty=format: | sort -u
git grep -n -I -E "AIza[0-9A-Za-z_-]{20,}|ghp_[0-9A-Za-z]{20,}|sk-[0-9A-Za-z]{20,}|service_role|BEGIN (RSA|EC|OPENSSH) PRIVATE KEY" $(git rev-list --all)
```

O que já se sabe deste repositório (revisar antes da virada):

- `app/google-services.json` é versionado e contém a chave de API do Firebase. Essa chave é um
  identificador público, não um segredo, mas precisa estar restrita por pacote e pelas impressões
  digitais SHA-1 usadas (debug e release), com App Check enforced e alertas de cota. O App Check
  usa o SHA-256 do certificado, que é outro cadastro. Não publique uma chave com permissões de
  administrador.
- Não há keystore, `local.properties`, debug token de App Check ou chave de serviço do Supabase
  versionados no histórico.
- Toda imagem de recibo usada em documentação ou release precisa ser fictícia e sem dados
  pessoais. Recibos reais ficam fora do repositório.
- Capturas locais em `capturas/` são ignoradas pelo Git. Não as force no índice.
- O e-mail do autor dos commits fica público. Se ele for pessoal e isso for um problema,
  decida antes da virada entre aceitar a exposição ou reescrever o histórico com autorização da
  pessoa. O agente não reescreve histórico nem faz force push sem essa autorização.

**Se um segredo real for encontrado:** rotacione-o primeiro, depois remova o valor do código e
avalie a reescrita do histórico. Apenas apagar o arquivo em um commit novo não remove o valor do
histórico.

## 3. Configuração do Firebase e do backend

- [ ] App Check enforced para Firebase AI Logic.
- [ ] Play Integrity configurado para distribuição fora da Play Store, com o SHA-256 do
      certificado de release.
- [ ] Chave do Firebase restrita ao pacote `com.oncheck.app` e às impressões digitais SHA-1
      usadas (debug e release). O passo a passo está na seção 9.
- [ ] Alertas de cota e orçamento do Gemini/Firebase configurados.
- [ ] Projeto Supabase de avaliação separado de qualquer projeto pessoal.
- [ ] RLS testado com dois usuários; nenhuma tabela pública sem política.
- [ ] Chave `service_role` só no servidor/CI, nunca no APK, no repositório ou em log.
- [ ] `google-services.json` revisado: sem clientes de outros apps, sem dados de terceiros.
- [ ] Debug tokens do App Check fora do Git e do APK de release.
- [ ] Projeto gratuito com check de disponibilidade para não pausar durante a avaliação.

## 4. Licença, privacidade e segurança

- [ ] `LICENSE` (MIT) revisado e com o titular correto. Se as artes de
      `docs/assets/branding/` não forem MIT, registrar a exceção no README ou em um `NOTICE`.
- [ ] `SECURITY.md` com o canal privado de vulnerabilidades (GitHub Security Advisories) e sem
      e-mail pessoal obrigatório.
- [ ] `docs/privacidade.md` publicado, com:
      - responsável pelo tratamento e contato;
      - dados coletados (despesas, fotos, texto de OCR, localização, conta);
      - o que sai do aparelho e para quem (Google/Firebase AI Logic, Supabase);
      - finalidade, base legal, retenção e exclusão;
      - direitos do titular (LGPD) e como exercê-los;
      - transferência internacional, quando aplicável;
      - data e versão da política.
- [ ] Exclusão de conta dentro do app, quando as contas forem entregues, e instruções para
      apagar os dados locais.
- [ ] Tela "Sobre" com versão, licenças de código aberto e link da política.
- [ ] Nenhum dado pessoal real em exemplos, prints, seeds ou fixtures.

## 5. Segurança do GitHub

- [ ] Branch protection/ruleset na `main`: PR obrigatório, CI verde, sem force push, sem
      exclusão.
- [ ] GitHub Actions com permissões padrão `read`; `contents: write` só no job de release.
- [ ] Workflows de fork exigem aprovação; sem `pull_request_target` com secrets.
- [ ] Actions fixadas em versões ou SHAs confiáveis; Dependabot para Actions e Gradle.
- [ ] Secret scanning e push protection ativados.
- [ ] CodeQL para Kotlin/Java, se disponível no plano público.
- [ ] Private vulnerability reporting ativado.
- [ ] Environments `release` com revisores obrigatórios.
- [ ] Colaboradores e tokens revisados; revogar o que não for mais necessário.

## 6. Repositório e documentação

- [ ] Descrição do repositório: "App Android para registrar despesas a partir de recibos com
      IA".
- [ ] Website apontando para a página de Releases.
- [ ] Tópicos: `android`, `kotlin`, `jetpack-compose`, `room`, `gemini`, `receipt-scanner`,
      `expense-tracker`.
- [ ] README com o caminho do avaliador em primeiro lugar: o que é, print/GIF, download do APK,
      requisitos, instalação em três passos e link para `docs/AVALIACAO.md`.
- [ ] Template de issue **Feedback da avaliação** e template de bug.
- [ ] Template de PR atualizado para exigir o impacto na avaliação e o caso de teste em
      `docs/AVALIACAO.md`.
- [ ] Links relativos conferidos; nenhum link para arquivo local, `capturas/` ou caminho da
      máquina de desenvolvimento.
- [ ] Badge do CI, licença e versão da release no README.
- [ ] Página inicial (GitHub Pages) publicando `docs/privacidade.md` e o guia do avaliador, se
      for usar URL pública fora do GitHub.

## 7. Virada para público

1. Faça a varredura final e resolva todos os itens bloqueantes.
2. Confirme que a release de avaliação está publicada e testada.
3. Confirme que o backend de avaliação está no ar e que o APK aponta para ele.
4. Mude a visibilidade em **Settings > General > Danger Zone > Change visibility**.
5. Verifique em uma janela anônima:
   - o README abre sem login;
   - a release e o APK baixam;
   - o checksum confere;
   - os links de privacidade, segurança e guia abrem;
   - o template de feedback aparece;
   - o CI da `main` continua verde.
6. Rode um `git clone` em uma pasta temporária, sem credenciais, e confira que o projeto abre
   com as instruções do README para desenvolvimento.
7. Acompanhe as primeiras 48 horas: issues, alertas de segurança, cota do Gemini, pausa do
   Supabase e erros de download.

## 8. Depois de público

- Não versione segredo, token, keystore, `local.properties`, captura local ou dado pessoal.
- Trate toda issue e PR como público; não cole dados de avaliadores.
- Use o canal privado para vulnerabilidades.
- Mantenha as releases antigas disponíveis e as notas de versão atualizadas.
- Se o backend ou o App Check mudar, publique uma release compatível antes de desligar o
  caminho antigo.
- Reavalie esta checklist a cada release com mudança de backend, assinatura ou permissões.

## 9. Restringir a chave Firebase

A chave em `app/google-services.json` identifica o projeto. Ela não é senha, mas sem restrição
qualquer cliente consegue gastar a cota do projeto. Em 24/12/2026 a Firebase Installations API
aceitou essa chave sem o pacote Android. A correção é no Google Cloud, não no Git.

Não troque o valor da chave no repositório. Não inclua `Generative Language API` na lista
permitida dessa chave: a leitura de recibo passa pelo Firebase AI Logic com App Check, não por
uma chave da Gemini Developer API.

1. Entre em [APIs e serviços > Credenciais](https://console.cloud.google.com/apis/credentials?project=oncheck-7be6f)
   com a conta dona do projeto `oncheck-7be6f`.
2. Abra a chave cujo valor é o `current_key` de `app/google-services.json`. O nome usual é
   `Android key (auto created by Firebase)`.
3. Em **Restrições de aplicativo**, escolha **Apps Android**. Adicione duas entradas, ambas com
   o pacote `com.oncheck.app`:
   - SHA-1 de **release**, já usado pelo APK de avaliação:
     `8F:B6:64:D5:B2:2E:48:F1:ED:45:20:1E:F8:43:0A:A2:DF:1E:EA:7E`
   - SHA-1 de **debug desta máquina**. Obtenha com `.\gradlew.bat :app:signingReport`. Em
     24/12/2026, o debug local era
     `31:CB:69:AA:2E:19:4D:61:D3:7F:6B:DD:64:9A:60:66:17:59:5C:FC`. Outra máquina tem outra
     impressão; some a dela também, senão o build de debug para de falar com o Firebase.
4. Em **Restrições de API**, mantenha **Restringir chave** e a lista de APIs do Firebase.
   Confirme que estas estão na lista, porque o app as usa:
   - Firebase Installations API
   - Firebase App Check API
   - Firebase AI Logic API (`firebasevertexai.googleapis.com`)
   - Identity Toolkit API e Token Service API, se o login Firebase existir no projeto
   - Firebase Management API
5. Confirme que **Generative Language API** não está na lista.
6. Salve. A restrição pode levar alguns minutos.
7. Em [Firebase App Check](https://console.firebase.google.com/project/oncheck-7be6f/appcheck),
   na aba APIs, a linha **Firebase AI Logic** deve mostrar **Básico: aplicado**. **Proteções
   contra repetição** fica **desativado**: o app usa o token de sessão padrão do App Check.
   Ligar a proteção contra repetição exige token de uso único no código; sem isso, a leitura
   com IA passa a receber 403.
8. Teste o app de debug neste aparelho ou emulador e o APK de release num celular com Play
   Services. Se aparecer `API_KEY_SERVICE_BLOCKED` ou 403 de chave, volte ao passo 4 e inclua
   só a API que a mensagem citar. Se o debug falhar e o release passar, falta o SHA-1 de debug.

## 10. Referências

- [GitHub: alterar a visibilidade do repositório](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/setting-repository-visibility)
- [GitHub: segurança em repositórios públicos](https://docs.github.com/en/code-security)
- [LGPD — Lei 13.709/2018](https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709.htm)
- [Firebase App Check com Play Integrity](https://firebase.google.com/docs/app-check/android/play-integrity-provider)
- [Chaves de API do Firebase](https://firebase.google.com/docs/projects/api-keys)
- [Política de privacidade do Firebase](https://firebase.google.com/support/privacy)
