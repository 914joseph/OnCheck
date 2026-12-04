# Spec — `chore/repositorio-publico`

| | |
|---|---|
| Fase | M8 · Prioridade P0 · Tamanho M |
| Depende de | todas as features e a release de avaliação publicada |
| Épico | Entrega para avaliadores |
| Issues | M8.25 (#130), M8.26 (#131), M8.27 (#132), M8.28 (#133) |
| Adequado para | Só com a pessoa no loop. Visibilidade do repositório, conta do Play Console, decisões de licença e política de privacidade são da pessoa; auditoria, docs e configuração são do ZCode com revisão. |

## 1. Resultado esperado

O repositório fica público sem segredo, dado pessoal ou configuração privada; com licença,
política de privacidade, canal de segurança, templates e README de avaliação; e um avaliador
anônimo consegue clonar, baixar o APK e abrir uma issue.

## 2. Contexto

O repositório é privado hoje e será público no fim. A abertura é irreversível na prática: o
histórico, as issues, os PRs e os logs ficam públicos. O `app/google-services.json` é versionado
e contém a chave de API do Firebase; ela é um identificador público, mas precisa de restrição e
App Check. Não há keystore, `local.properties` ou chave de serviço no histórico, mas a auditoria
precisa confirmar isso e procurar outros segredos.

As regras para agentes já foram atualizadas em `AGENTS.md` para tratar o repositório como
público. O checklist operacional está em `docs/REPOSITORIO-PUBLICO.md`; este spec transforma o
checklist em tarefas verificáveis.

**Leia antes de começar**

1. `docs/REPOSITORIO-PUBLICO.md`: checklist completo.
2. `AGENTS.md`, seção "Entrega para avaliadores".
3. `README.md`, `LICENSE`, `.github/` e `.gitignore`.
4. `app/google-services.json` (sem copiar o conteúdo para o PR).
5. `docs/AVALIACAO.md` e `docs/RELEASE.md`.
6. Configurações do repositório no GitHub: Actions, branches, security.

**Estado atual:** repositório privado, licença MIT, sem `SECURITY.md`, sem política de
privacidade, sem template de feedback, sem release. O Firebase API key aparece no
`google-services.json` versionado e no histórico; não há outro segredo conhecido.

## 3. Decisões já tomadas

- A licença do código é MIT. As artes de marca têm tratamento próprio e precisam de confirmação
  da pessoa antes da publicação.
- O `google-services.json` pode continuar versionado se a chave estiver restrita e o App Check
  enforced; se a auditoria recomendar removê-lo, o CI e o README precisam ser ajustados no mesmo
  PR.
- A política de privacidade fica em `docs/privacidade.md` e é publicada por GitHub Pages ou link
  público equivalente.
- Segurança por GitHub Security Advisories; sem e-mail pessoal obrigatório.
- O histórico só é reescrito com autorização explícita da pessoa. O agente não faz force push.
- A virada para público é o último passo, depois da release testada.

## 4. Tarefas

### M8.25 — Auditoria de segredos, dados e configuração

- **O que:** varrer histórico, arquivos, Actions e configuração; rotacionar segredo real;
  garantir que o App Check e as chaves estão restritos.
- **Arquivos:** criar `docs/evidencias/repositorio-publico.md` com o resultado; alterar
  `.gitignore`, `security` ou configuração se necessário.
- **Como:**
  1. Rode as varreduras de `docs/REPOSITORIO-PUBLICO.md` em todo o histórico. Se a ferramenta não
     estiver instalada, registre o comando e o resultado obtido.
  2. Confira o `google-services.json`: projeto correto, sem clientes de outros apps, chave
     restrita ao pacote e às impressões digitais usadas, App Check enforced.
  3. Revise logs e artifacts do GitHub Actions: nenhum token, keystore, debug token ou chave de
     serviço impresso.
  4. Revise issues, PRs e comentários: nenhum dado pessoal, recibo real, e-mail, endereço ou
     credencial.
  5. Revise `docs/`, `README.md` e capturas: nenhum caminho local, print com dados reais ou link
     privado.
  6. Se encontrar um segredo real, rotacione primeiro e registre o incidente. Não apague apenas
     o arquivo.
- **Critérios de aceitação:**
  - [ ] Varredura de histórico executada e resultado registrado.
  - [ ] Nenhum segredo real ativo no repositório ou no histórico.
  - [ ] A chave do Firebase está restrita e o App Check enforced.
  - [ ] Logs, issues e PRs revisados; nenhum dado pessoal.
  - [ ] `google-services.json` revisado e decisão registrada (manter ou remover).
  - [ ] O relatório de evidência não contém o valor de nenhum segredo.
- **Verificação:** comandos da seção 2 do checklist, `gh api` para configurações, revisão manual
  do relatório.
- **Não fazer:** publicar o valor de uma chave no PR, reescrever histórico sem autorização ou
  considerar "não achei" como auditoria concluída.
- **Ponto de verificação:** nenhum bloqueante antes de seguir.

### M8.26 — Licença, privacidade e segurança

- **O que:** publicar os documentos legais e de segurança que o avaliador e o repositório público
  precisam.
- **Arquivos:** criar `SECURITY.md`, `docs/privacidade.md` e, se necessário, `NOTICE`; atualizar
  `README.md` e a tela Sobre do app, se a feature existir; alterar `LICENSE` só com decisão da
  pessoa.
- **Como:**
  1. Confirme com a pessoa o titular da licença e se as artes de `docs/assets/branding/` são MIT
     ou têm exceção. Registre no README/NOTICE.
  2. Escreva `SECURITY.md` com o canal privado (GitHub Security Advisories), versões suportadas e
     o que não fazer (não abrir issue pública com detalhe de exploração).
  3. Escreva `docs/privacidade.md` com responsável/contato, dados, finalidade, base legal,
     compartilhamento (Google/Firebase AI Logic e Supabase), retenção, exclusão, direitos LGPD,
     transferência internacional e data/versão. Não use placeholder.
  4. Descreva como excluir a conta no app, quando existir, e como apagar os dados locais.
  5. Atualize a tela Sobre para linkar a política e as licenças de código aberto, se a feature
     estiver no escopo; caso contrário, registre a pendência.
  6. Publique a política em URL pública (GitHub Pages ou equivalente) e confira o link anônimo.
- **Critérios de aceitação:**
  - [ ] `SECURITY.md` existe e o private vulnerability reporting está ativo.
  - [ ] A política de privacidade está publicada, em português, com contato e sem placeholder.
  - [ ] O app e a política descrevem o mesmo fluxo de dados.
  - [ ] A licença do código e a exceção das artes estão claras.
  - [ ] O link da política abre sem login.
- **Verificação:** abrir os links em janela anônima; conferir a política contra o código;
  revisar o README.
- **Não fazer:** inventar base legal, prometer anonimato, usar e-mail pessoal se não quiser
  expô-lo ou copiar política de outro app.
- **Ponto de verificação:** a pessoa revisa o texto legal antes de publicar.

### M8.27 — Metadados, templates e segurança do GitHub

- **O que:** preparar o repositório para receber o público e reduzir risco de abuso.
- **Arquivos:** criar/alterar `.github/ISSUE_TEMPLATE/feedback-avaliacao.yml`,
  `.github/pull_request_template.md`, `.github/dependabot.yml`, configurações de repositório;
  atualizar `README.md`.
- **Como:**
  1. Preencha descrição, website (Releases), tópicos e imagem social do repositório.
  2. Ative branch protection/ruleset na `main`: PR, CI verde, sem force push, sem exclusão.
  3. Configure Actions com permissão padrão `read`; `contents: write` só no release; exigir
     aprovação para workflows de fork; sem `pull_request_target` com secrets.
  4. Ative secret scanning, push protection, Dependabot e CodeQL (se disponível). Fixe actions
     em versões/SHAs confiáveis.
  5. Ative private vulnerability reporting e o template de feedback.
  6. Revise o template de PR para exigir o caso de teste em `docs/AVALIACAO.md` e o impacto na
     avaliação.
  7. Confira que o README, os templates e os links funcionam com o repositório ainda privado.
- **Critérios de aceitação:**
  - [ ] Metadados do repositório preenchidos.
  - [ ] `main` protegida e CI obrigatório.
  - [ ] Actions sem permissão de escrita desnecessária e com fork protegido.
  - [ ] Secret scanning, Dependabot e CodeQL ativos ou justificados.
  - [ ] Template de feedback e de PR visíveis e úteis.
- **Verificação:** `gh api repos/{owner}/{repo}` para configurações; abrir templates; simular um
  PR sem permissão; conferir alerts.
- **Não fazer:** dar `write` global ao Actions, usar action sem versão ou deixar segredo em
  variável de ambiente global.
- **Ponto de verificação:** revisar as configurações com a pessoa.

### M8.28 — Virada para público e verificação anônima

- **O que:** tornar o repositório público e provar que o caminho do avaliador funciona sem
  credenciais.
- **Arquivos:** atualizar `README.md`, `docs/AVALIACAO.md` e
  `docs/evidencias/repositorio-publico.md` com a data e o resultado; nenhum novo segredo.
- **Como:**
  1. Faça a varredura final e confirme que a release está publicada e testada.
  2. Confirme que o backend de avaliação está no ar e que o APK aponta para ele.
  3. Mude a visibilidade em **Settings > General > Danger Zone > Change visibility**.
  4. Em janela anônima, confira: README, release, download do APK, checksum, links de
     privacidade/segurança/guia, template de feedback e CI.
  5. Clone em uma pasta temporária sem credenciais e siga o README de desenvolvimento; o build
     do avaliador não deve ser necessário para testar o APK.
  6. Acompanhe 48 horas: issues, alertas, cota, pausa do Supabase e downloads.
  7. Registre a evidência com data, URL e resultado.
- **Critérios de aceitação:**
  - [ ] `gh repo view` mostra o repositório público.
  - [ ] Um usuário anônimo baixa o APK e o checksum confere.
  - [ ] Os links públicos abrem sem login.
  - [ ] O clone anônimo funciona e o README de desenvolvimento é suficiente.
  - [ ] Nenhum segredo ou dado pessoal aparece na verificação final.
  - [ ] O CI da `main` continua verde depois da virada.
- **Verificação:** `gh api`, `curl -I` no asset da release, clone em pasta temporária, navegador
  anônimo.
- **Não fazer:** abrir o repositório antes da auditoria, publicar a release e sumir ou deixar o
  backend sem monitoramento na janela.
- **Ponto de verificação:** a virada é o último commit/ação da entrega; não continue alterando
  configurações sem registrar.

## 5. Fora do escopo

- Alterar a licença sem decisão da pessoa.
- Publicar na Google Play Store.
- Criar um site institucional completo.
- Reescrever o histórico por causa de uma chave pública do Firebase, a menos que a pessoa decida.

## 6. Pegadinhas

- Apagar um segredo em um commit novo não o remove do histórico.
- GitHub Actions logs antigos continuam públicos; revise artifacts e logs, não só o código.
- O GitHub pode manter caches de páginas e links; teste em janela anônima e aguarde a
  propagação.
- O e-mail do commit fica público; decida antes da virada.
- A política de privacidade precisa refletir o que o app realmente envia, inclusive a imagem do
  recibo e a localização.

## 7. Commits sugeridos

```text
chore(seguranca): auditar historico e restringir chaves          refs #n
docs(privacidade): publicar politica e canal de seguranca        refs #n
chore(github): configurar templates, protecao e metadados        refs #n
docs(entrega): registrar virada publica e verificacao anonima    refs #n
```

## 8. Para a pessoa revisar

- Revisar e aprovar a política de privacidade e a licença das artes.
- Confirmar a conta do Play Console, o App Check e as restrições da chave.
- Autorizar a mudança de visibilidade e acompanhar as primeiras 48 horas.
