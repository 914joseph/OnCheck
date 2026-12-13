# ADR 0004 — Confirmação de e-mail no cadastro

- **Status:** Aceito (o responsável ligou **Confirm email** no projeto Supabase em 2026-12-12)
- **Data:** 2026-12-12
- **Specs de origem:** `docs/specs/M4/feat-contas-cadastro-email-senha.md` (M4.16)

## Contexto

O cadastro com e-mail e senha usa o Supabase Auth. A opção **Confirm email** (em
**Authentication > Providers > Email**) decide se a conta já nasce com sessão ou se a pessoa precisa
clicar no link enviado por e-mail antes de entrar. A primeira proposta deste ADR era deixá-la
desligada para a avaliação; o responsável pelo projeto decidiu ligá-la, e o app já suporta os dois
estados.

O provedor de e-mail embutido do plano gratuito tem um limite baixo de envios por hora para o
projeto inteiro e responde `over_email_send_rate_limit` (HTTP 429) ao ultrapassá-lo. Isso foi
observado de verdade: depois de algumas tentativas de cadastro, todos os cadastros novos e todos os
reenvios foram recusados por cerca de uma hora, até o limite liberar.

## Decisão

1. **Projeto de avaliação:** **Confirm email ligado.** A conta só entra depois de clicar no link.
2. **SMTP próprio configurado** em **Authentication > Emails > SMTP Settings** (2026-12-13), com uma
   conta Gmail e senha de app, remetente "OnCheck". Depois disso quatro cadastros seguidos foram
   aceitos e o e-mail chegou com o nome do remetente certo. Sem o SMTP próprio, cadastros e reenvios
   eram recusados por cerca de uma hora (`over_email_send_rate_limit`). Para a produção real, o Gmail
   (cerca de 500 e-mails por dia) deve ser trocado por um provedor transacional com domínio próprio,
   no `chore/backend-avaliacao` (M8.17). A senha de app fica só no painel do Supabase.
3. **Site URL e Redirect URLs** apontam para `https://914joseph.github.io/OnCheck/confirmado`
   (2026-12-13). O link do e-mail confirma a conta e redireciona para essa página, que é estática
   (`docs/confirmado/index.html`, sem script) e diz para voltar ao app e tocar em **Entrar**. Ela só
   é publicada com o GitHub Pages ativo em **Settings > Pages** (branch `main`, pasta `/docs`), o que
   exige o merge e, enquanto o repositório for privado, um plano do GitHub que permita Pages
   privado. Sem a publicação a pessoa vê um 404, mas a conta fica confirmada do mesmo jeito.
4. **O app suporta os dois estados** e nada no código depende da escolha:
   - confirmação desligada: o cadastro abre a sessão e o Perfil mostra "E-mail verificado";
   - confirmação ligada: o cadastro termina na tela "Confirme seu e-mail", com reenvio; entrar antes
     de confirmar mostra o aviso e oferece o reenvio; depois de confirmar, entrar abre a sessão e o
     Perfil mostra "E-mail verificado". O Perfil de uma sessão não verificada mostra "E-mail não
     verificado" com "Reenviar" e "Já confirmei", sem bloquear o uso do app nem a sincronização.
5. **Reenvio com respeito ao limite:** o app espera 60 s entre envios e, se o servidor responder que
   o limite foi atingido, mostra uma mensagem própria ("O limite de e-mails foi atingido…").
6. **O app não revela quais e-mails existem.** O reenvio responde igual exista a conta ou não, e o
   Supabase, com a confirmação ligada, devolve sucesso também ao cadastrar um e-mail que já existe
   (proteção contra enumeração, conforme a documentação do Supabase): nesse caso a tela mostra
   "Confirme seu e-mail" em vez de "e-mail já cadastrado". Conferido no emulador: cadastrar de novo
   um e-mail já confirmado levou à tela "Confirme seu e-mail".

## Consequências

- Com a confirmação ligada, cada avaliador precisa de uma caixa de e-mail que consiga abrir. O
  roteiro de avaliação (`docs/AVALIACAO.md`, AV-26 e AV-73) descreve esse caminho.
- O envio depende da conta Gmail do responsável: se a senha de app for revogada ou o limite diário
  do Gmail estourar, cadastros e reenvios passam a falhar com erro do servidor.
- O erro "Este e-mail já está cadastrado." deve aparecer só com a confirmação desligada. Com ela
  ligada, o caso é tratado como o de um cadastro novo.
- O estado "e-mail não verificado" no Perfil exige uma sessão aberta antes da confirmação, o que só
  acontece se a opção for ligada depois de a conta existir. Por isso ele é coberto por testes
  unitários (`ProfileViewModelTest`) e não por captura no aparelho.

## Reabrir esta decisão se

1. o projeto ganhar um SMTP próprio (o limite deixa de existir e o aviso do roteiro pode sair);
2. a avaliação exigir criar muitas contas em pouco tempo;
3. o Supabase mudar o limite do provedor embutido.
