# Política de privacidade do OnCheck

Esta política descreve o que o OnCheck faz com os dados nesta versão do app. Ela vale para o uso no aparelho, inclusive sem internet. O texto público definitivo, com o responsável pelo tratamento e os canais oficiais, será publicado antes da abertura do repositório.

## O que fica no aparelho

As despesas confirmadas ficam no banco local (Room). Itens da nota e a foto do recibo continuam no aparelho nesta versão, salvo quando você cria um link da nota. O tema, os lembretes e a escolha de usar o app como visitante também ficam só no aparelho.

## Leitura do recibo

O OCR roda no aparelho com ML Kit, inclusive quando a IA falha. O texto reconhecido pode ser enviado ao Gemini junto com a imagem do recibo para a extração. Se a IA não responder, os campos são preenchidos só com a leitura local e um aviso pede conferência.

A chamada ao Gemini passa pelo Firebase AI Logic. A imagem ou o texto do recibo sai do aparelho e é processado pelo Google.

## Conta e sincronização

A conta é opcional. Sem entrar, o app funciona como visitante e os dados ficam só no aparelho.

Quando você confirma o envio das despesas deste aparelho, ou toca em **Sincronizar agora**, o e-mail da conta, as categorias e as despesas (sem os itens da nota e sem a foto) ficam no Supabase. O RLS isola os dados de cada conta. O comprovante da família, quando anexado, sobe para um bucket privado do Supabase Storage. O banco guarda só o caminho do arquivo. A leitura usa URL assinada de curta duração.

Entrar com Google envia o ID token dessa conta ao Supabase, que lê dele o e-mail.

## Link da nota

Se você cria um link da nota, o instantâneo (estabelecimento, valor, data, categoria, observações, itens e local) e, se houver, a foto ficam no Supabase por 7 dias ou até você revogar. Quem tiver o link vê esses dados sem entrar na conta.

## Localização

A localização só é usada quando você pede "usar localização atual" e concede a permissão. Para transformar a localização em endereço e para buscar um endereço digitado, o app envia as coordenadas ou o texto da busca ao serviço de geocodificação do sistema, que no Android é do Google.

## Anúncios e venda de dados

O app não vende dados nem usa anúncios.

## Exclusão

Você pode apagar os dados deste aparelho em Configurações > Dados. Isso não altera a nuvem. Com uma conta, sincronizar de novo pode trazer de volta o que já estava na nuvem.

Para apagar a conta e os dados na nuvem, use Gerenciar conta > Excluir conta, com sessão iniciada.

Não insira dados de terceiros sem autorização.
