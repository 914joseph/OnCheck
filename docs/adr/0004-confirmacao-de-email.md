# ADR 0004 — Confirmação de e-mail no cadastro

- **Status:** Proposto (aguarda confirmação da pessoa responsável pelo projeto Supabase)
- **Data:** 2026-12-12
- **Specs de origem:** `docs/specs/M4/feat-contas-cadastro-email-senha.md` (M4.16)

## Contexto

O cadastro com e-mail e senha usa o Supabase Auth. A opção **Confirm email** (em
**Authentication > Providers > Email**) decide se a conta já nasce com sessão ou se a pessoa precisa
clicar no link enviado por e-mail antes de entrar. O provedor de e-mail embutido do plano gratuito
envia no máximo **2 e-mails por hora** para todo o projeto e recusa novo envio ao mesmo endereço em
menos de 60 s (risco já registrado na seção 2 do `docs/ROADMAP.md`). Os avaliadores vão criar contas
de teste em sequência: com a confirmação ligada e o provedor embutido, a terceira conta da hora não
recebe o e-mail e o fluxo trava.

## Decisão

1. **Projeto de avaliação:** manter **Confirm email desligado**. É o estado em que o projeto já está
   (`README.md`, passo 9; `docs/PLANO-CORE-FINAL.md`; casos AV-26 a AV-30 do roteiro) e o único que
   não depende de quota de e-mail durante a avaliação.
2. **Produção real:** ligar **Confirm email** e configurar **SMTP próprio** em **Authentication >
   Emails > SMTP Settings**, o que remove o limite do provedor embutido. Esta decisão fica para o
   `chore/backend-avaliacao` (M8.17) e para quem publicar o app além da avaliação.
3. **O app suporta os dois estados** e nada no código depende da escolha:
   - confirmação desligada: o cadastro abre a sessão e o Perfil mostra "E-mail verificado";
   - confirmação ligada: o cadastro termina na tela "Confirme seu e-mail", com reenvio; entrar antes
     de confirmar mostra o aviso e oferece o reenvio; o Perfil mostra "E-mail não verificado" com
     "Reenviar e-mail de confirmação" e "Já confirmei", sem bloquear o uso do app nem a sincronização.
4. **Reenvio com respeito ao limite:** o app espera 60 s entre envios e, se o servidor responder que
   o limite foi atingido, mostra uma mensagem própria. A resposta do reenvio é a mesma exista o
   e-mail na base ou não, para o app não revelar quais e-mails estão cadastrados.

## Consequências

- Com a confirmação desligada, qualquer pessoa pode criar conta com um e-mail que não é dela. Para a
  avaliação isso é aceitável: as contas guardam só despesas de teste, e o RLS isola os dados de cada
  conta.
- Ligar a confirmação sem SMTP próprio reintroduz o limite de 2 e-mails por hora. Quem ligar precisa
  configurar o SMTP no mesmo passo.
- O estado "não verificado" só é exercitado com a confirmação ligada; por isso o roteiro de
  avaliação trata esse caso como opcional e o PR registra o que foi e o que não foi conferido no
  aparelho.

## Reabrir esta decisão se

1. a avaliação passar a exigir e-mails reais de contato dos avaliadores;
2. o projeto sair do plano gratuito ou ganhar um SMTP próprio;
3. o Supabase mudar o limite do provedor embutido.
