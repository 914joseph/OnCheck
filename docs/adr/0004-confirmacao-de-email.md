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
2. **Antes da release de avaliação:** configurar **SMTP próprio** em **Authentication > Emails >
   SMTP Settings** (pendência do `chore/backend-avaliacao`, M8.17). Sem isso, a terceira pessoa
   que tentar criar conta na mesma hora não recebe o e-mail e o fluxo trava. Se não houver SMTP até
   a entrega, desligar **Confirm email** é a alternativa que mantém o roteiro de avaliação
   executável.
3. **Configurar a Site URL** em **Authentication > URL Configuration**. Hoje ela não está definida:
   o link do e-mail confirma a conta, mas redireciona para `http://localhost:3000`, que não abre no
   celular. A conta fica confirmada mesmo assim; a pessoa volta ao app e toca em **Entrar**.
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
   "Confirme seu e-mail" em vez de "e-mail já cadastrado". Esse comportamento não foi conferido no
   aparelho, porque o limite de e-mails do provedor embutido impediu novos cadastros durante os
   testes.

## Consequências

- Com a confirmação ligada, cada avaliador precisa de uma caixa de e-mail que consiga abrir, e o
  limite do provedor embutido pode bloquear o cadastro por até uma hora. O roteiro de avaliação
  (`docs/AVALIACAO.md`, AV-26 e AV-73) descreve esse caminho e o que fazer quando o limite aparece.
- O erro "Este e-mail já está cadastrado." deve aparecer só com a confirmação desligada. Com ela
  ligada, o caso é tratado como o de um cadastro novo.
- O estado "e-mail não verificado" no Perfil exige uma sessão aberta antes da confirmação, o que só
  acontece se a opção for ligada depois de a conta existir. Por isso ele é coberto por testes
  unitários (`ProfileViewModelTest`) e não por captura no aparelho.

## Reabrir esta decisão se

1. o projeto ganhar um SMTP próprio (o limite deixa de existir e o aviso do roteiro pode sair);
2. a avaliação exigir criar muitas contas em pouco tempo;
3. o Supabase mudar o limite do provedor embutido.
