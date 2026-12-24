# Política de privacidade do OnCheck

Versão 1.0 — 24/12/2026

Esta política descreve o que o OnCheck faz com os dados nesta versão do app. Ela vale para o uso no aparelho, inclusive sem internet.

## Responsável e contato

O responsável pelo tratamento nesta versão de avaliação é o titular do projeto OnCheck (Josê).

Para pedir acesso, correção, exclusão ou informação sobre os dados, use um destes caminhos:

- no app, **Gerenciar conta > Excluir conta**, com sessão iniciada;
- no app, **Configurações > Dados**, para apagar só o aparelho;
- o canal privado em [`SECURITY.md`](../SECURITY.md), sem abrir issue pública com dado pessoal.

Não envie recibo real, senha ou documento de identidade por issue pública.

## O que fica no aparelho

As despesas confirmadas ficam no banco local (Room). Itens da nota e a foto do recibo continuam no aparelho nesta versão, salvo quando você cria um link da nota. O tema, os lembretes e a escolha de usar o app como visitante também ficam só no aparelho.

## Leitura do recibo

O OCR roda no aparelho com ML Kit, inclusive quando a IA falha. O texto reconhecido pode ser enviado ao Gemini junto com a imagem do recibo para a extração. Se a IA não responder, os campos são preenchidos só com a leitura local e um aviso pede conferência.

A chamada ao Gemini passa pelo Firebase AI Logic. A imagem ou o texto do recibo sai do aparelho e é processado pelo Google.

Finalidade: extrair estabelecimento, valor, data, categoria e itens para a tela de revisão. Base: execução do recurso que você pediu ao escanear a nota. Você confirma os dados antes de gravar.

## Conta e sincronização

A conta é opcional. Sem entrar, o app funciona como visitante e os dados ficam só no aparelho.

Quando você confirma o envio das despesas deste aparelho, ou toca em **Sincronizar agora**, o e-mail da conta, as categorias e as despesas (sem os itens da nota e sem a foto) ficam no Supabase. O RLS isola os dados de cada conta. O comprovante da família, quando anexado, sobe para um bucket privado do Supabase Storage. O banco guarda só o caminho do arquivo. A leitura usa URL assinada de curta duração.

Entrar com Google envia o ID token dessa conta ao Supabase, que lê dele o e-mail.

Finalidade: criar a conta, autenticar e sincronizar os dados que você escolheu enviar. Base: execução do serviço de conta que você solicitou.

## Link da nota

Se você cria um link da nota, o instantâneo (estabelecimento, valor, data, categoria, observações, itens e local) e, se houver, a foto ficam no Supabase por 7 dias ou até você revogar. Quem tiver o link vê esses dados sem entrar na conta.

Finalidade: compartilhar aquela nota com quem receber o link. Base: ação explícita sua ao criar o link.

## Localização

A localização só é usada quando você pede "usar localização atual" e concede a permissão. Para transformar a localização em endereço e para buscar um endereço digitado, o app envia as coordenadas ou o texto da busca ao serviço de geocodificação do sistema, que no Android é do Google.

Finalidade: preencher o local da despesa. Base: consentimento da permissão e o pedido de usar a localização.

## Quem recebe dados

- **Google / Firebase AI Logic:** imagem ou texto do recibo, quando a leitura com IA é tentada; geocodificação do sistema, quando você usa localização ou busca endereço.
- **Supabase:** e-mail e dados de conta, categorias, despesas sincronizadas, comprovante de família, foto de perfil e o conteúdo de um link da nota, quando você usa esses recursos.

O app não vende dados nem usa anúncios.

## Transferência internacional

Google e Supabase podem processar dados fora do Brasil, conforme a infraestrutura desses serviços. O envio só ocorre nos fluxos descritos acima.

## Retenção

- No aparelho: até você apagar os dados locais ou desinstalar o app.
- Na conta Supabase: enquanto a conta existir, ou até você excluí-la.
- Link da nota: 7 dias, ou até você revogar.
- Recibo enviado ao Google: segue a retenção do Firebase AI Logic / Gemini para essa chamada. O OnCheck não guarda essa cópia em servidor próprio.

## Direitos do titular

Você pode pedir confirmação de tratamento, acesso, correção, exclusão, informação sobre compartilhamento e revogação de consentimento, nos limites da LGPD (Lei 13.709/2018).

A exclusão da conta no app remove a conta e os dados na nuvem daquela conta. Apagar os dados em Configurações > Dados não altera a nuvem. Com uma conta, sincronizar de novo pode trazer de volta o que já estava na nuvem.

## Exclusão

Você pode apagar os dados deste aparelho em Configurações > Dados. Isso não altera a nuvem.

Para apagar a conta e os dados na nuvem, use Gerenciar conta > Excluir conta, com sessão iniciada.

Não insira dados de terceiros sem autorização.
