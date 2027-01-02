# Guia do avaliador — OnCheck

Este documento é para quem vai avaliar o OnCheck em um celular Android. Ele explica como
baixar e instalar o APK, o que é necessário no aparelho, como testar cada feature e como
reportar um problema.

> **Status em 12/12/2026:** o APK de release 0.2.0 está assinado e foi testado no emulador
> `Medium_Phone_API_37.0`. A publicação em
> [Releases](https://github.com/914joseph/OnCheck/releases) e o teste em celular real ainda
> dependem da configuração dos segredos do workflow e de um aparelho com Google Play Services.
> As linhas marcadas com ⏳ ainda não foram verificadas no APK; as marcadas com ✅ foram
> executadas no APK de release ou já estão cobertas por teste automatizado.

## 1. O que é o OnCheck

O OnCheck registra despesas pessoais. A entrada principal é a foto de um recibo: o app lê o
texto no próprio aparelho, usa IA para extrair estabelecimento, valor, data e categoria, e
mostra uma tela de revisão antes de salvar. Também é possível cadastrar uma despesa manualmente,
editar, excluir e organizar tudo por categorias.

## 2. Requisitos do aparelho

| Item | Requisito |
|---|---|
| Android | 8.0 (API 26) ou superior. O app é compilado para API 37 e tem `targetSdk` 36. |
| Google Play Services | Necessário para a leitura com IA. O App Check usa Play Integrity; emuladores, aparelhos sem Play Services, com root ou custom ROM podem ser recusados. Quando a IA é recusada ou falha, o app preenche a revisão com a leitura feita no próprio aparelho e pede para conferir. |
| Câmera ou galeria | A câmera é opcional: dá para escolher uma foto da galeria. A permissão de câmera é pedida só ao abrir o scanner. |
| Internet | Necessária para a IA e para a sincronização. Sem internet, o app continua abrindo e as despesas locais funcionam; o envio fica pendente e é tentado de novo quando a rede volta. |
| Localização | Opcional: a permissão aproximada é pedida só ao tocar em "Usar localização atual". O endereço vem do serviço de geocodificação do sistema, que precisa de internet. Com a permissão aproximada, o Android só aciona os provedores de posição para o app quando eles estão há mais de 10 minutos sem calcular uma; num emulador parado, repetir o teste antes disso mostra a mensagem de tempo esgotado. Espere, ou use "Buscar endereço". |
| Conta | Opcional. Dá para entrar com e-mail e senha ou com Google, e recuperar a senha por e-mail. A Família exige conta. Sem entrar, o app funciona como visitante e os dados ficam só no aparelho. O login com Google precisa de uma conta Google no aparelho e do provedor configurado no projeto. O link de "Esqueci a senha" só abre o app se `oncheck://redefinir-senha` estiver nas Redirect URLs do Supabase. |
| Espaço livre | Suficiente para o APK e para as fotos de recibo que você testar. |

**Não use um emulador para avaliar a IA.** O Play Integrity pode recusar emuladores e o
resultado não representa um celular real. Emulador serve para conferir layout e fluxos sem IA:
nele, a leitura cai no modo local e os campos vêm do OCR do aparelho, com aviso.

## 3. Download e instalação

1. Abra [github.com/914joseph/OnCheck/releases](https://github.com/914joseph/OnCheck/releases).
2. Na release mais recente, baixe o arquivo `OnCheck-<versão>.apk`.
3. Confira o checksum, se quiser. Na mesma release há um arquivo `.sha256`.
   - Windows (PowerShell): `Get-FileHash .\OnCheck-<versão>.apk -Algorithm SHA256`
   - Linux: `sha256sum OnCheck-<versão>.apk`
   - macOS: `shasum -a 256 OnCheck-<versão>.apk`
   O valor precisa ser igual ao conteúdo do `.sha256`.
4. Abra o APK baixado. O Android vai pedir para permitir a instalação de apps desta fonte
   (navegador ou gerenciador de arquivos). Autorize apenas para essa instalação.
5. Se já existir uma versão do OnCheck instalada, instale por cima. A atualização mantém os
   dados locais quando o APK tem a mesma assinatura e um `versionCode` maior.
6. Abra o app e siga o primeiro uso.

> **Atenção:** desinstalar o app apaga as despesas locais. Se você tiver uma conta, sincronize
> antes de desinstalar.

### Primeiro uso

- **Continuar como visitante:** usa só o armazenamento local, sem conta. É o caminho mais
  rápido para testar o básico.
- **Entrar ou criar conta:** necessário para sincronizar entre aparelhos e para usar a Família. Dá para entrar com
  e-mail e senha ou, na tela Entrar, com Google.
- **Permissões:** a câmera é pedida no scanner. Negar a permissão não pode impedir o cadastro
  manual nem a escolha de uma foto da galeria. Notificações e localização só devem ser pedidas
  quando a feature correspondente for usada.

## 4. Contas e dados de teste

As notas da release trazem:

- o link para o pacote de recibos fictícios em `docs/assets/recibos-exemplo/`;
- o valor esperado de cada recibo de exemplo, para conferir a extração;
- as limitações conhecidas daquela versão.

Nesta release, a conta é criada no próprio app, com e-mail e senha. O projeto Supabase de
avaliação pode ficar com **Confirm email** desligado, para o cadastro abrir sessão na hora, ou
ligado, para testar a confirmação. Nos dois casos, a troca de e-mail da conta só pode ser
conferida com o envio de e-mail (SMTP) funcionando. Não há conta de demonstração pronta: crie a
sua com um e-mail que você não use em outros serviços.

**Nunca use dados pessoais reais nos testes.** Use recibos fictícios e não coloque dados
sensíveis nas observações.

A foto e o nome do Perfil ficam na tabela `profiles` e no bucket privado `avatars`. Esse bucket
entra com a migration `supabase/migrations/20261214120000_avatars_bucket.sql`, que precisa estar
aplicada no projeto Supabase de avaliação. Sem ela, editar o nome ainda funciona e trocar a foto
falha com uma mensagem em português.

A exclusão de conta usa a função `delete_account()` da migration
`supabase/migrations/20261214130000_delete_account.sql`, que também precisa estar aplicada no
projeto de avaliação. Sem ela, a exclusão mostra uma mensagem em português, mantém a sessão e não
apaga nada no aparelho. O link da nota usa as migrations
`supabase/migrations/20261222100000_expense_share_links.sql` e
`supabase/migrations/20261222110000_current_expense_share_columns.sql`, que também precisam
estar aplicadas no projeto de avaliação. Sem elas, criar o link falha. O evento da família usa
as migrations `supabase/migrations/20261224120000_event_family_schema.sql`,
`supabase/migrations/20261224120100_event_family_rls.sql`,
`supabase/migrations/20261224120200_event_receipts_bucket.sql` e
`supabase/migrations/20270101120000_event_stage_shared_expense_pointer.sql`, que também
precisam estar aplicadas no projeto de avaliação. Sem elas, o evento pode aparecer no mesmo
aparelho e falhar no outro, e a foto da despesa incluída não sobe. A troca de senha, estando logado, não depende de configuração extra do
projeto. A recuperação por e-mail ("Esqueci a senha") depende de `oncheck://redefinir-senha` em
**Authentication > URL Configuration > Redirect URLs**. Sem essa URL, o link do e-mail não abre o
app.

A primeira sincronização é explícita. Se o aparelho tiver despesas de visitante, entrar na conta
pergunta quantas são e só envia se você tocar em **Enviar**. **Agora não** mantém os dados no
aparelho e não envia. Sem essa pergunta, ou depois de recusar, o primeiro envio continua no toque
em **Sincronizar agora** no Perfil ou ao puxar a lista da Home. Ela envia categorias e despesas;
itens da nota e foto do recibo continuam só no aparelho. Depois da primeira sincronização
concluída, o app também sincroniza ao abrir, ao salvar e quando há rede. Entrar na conta, sozinho,
não envia despesa criada como visitante. A foto do perfil é outra coisa:
ela sobe na hora em que você confirma o recorte, não no botão de sincronizar. Ao sair da conta, o app apaga
as despesas e categorias locais depois da confirmação. O que já foi sincronizado continua na
conta; o que nunca subiu é perdido. Para testar com duas contas, saia de uma, crie ou entre na
outra e sincronize.

## 5. Roteiro de teste

Legenda: ✅ fluxo presente e verificado no APK de release (emulador, quando indicado) ·
⏳ planejado no roadmap ou ainda não verificado · — não disponível nesta release.

O ✅ indica que o fluxo existe no código e que o caso foi executado no APK de release no
emulador, salvo indicação contrária. O teste em celular real com Google Play Services, incluindo
a IA, ainda é obrigatório antes da publicação da release de avaliação. Cada linha é um caso de
teste. O resultado esperado é o que deve acontecer; se algo diferente acontecer, reporte com o ID
do caso (por exemplo, `AV-12`).

### 5.1 Instalação e primeiro uso

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-01 | Instale o APK em um celular limpo e abra o app. | A tela "Bem-vindo" oferece Entrar, Criar conta e Continuar como visitante. Tocar em **Continuar como visitante** abre a tela inicial vazia, com o botão de escanear, sem pedir login. O voltar do sistema sai do app em vez de voltar ao "Bem-vindo". | ⏳ |
| AV-02 | Feche e abra o app de novo. | O app abre direto na tela inicial, sem mostrar o "Bem-vindo" outra vez; nenhum dado é perdido. | ⏳ |
| AV-03 | Negue a permissão de câmera ao abrir o scanner. | Aparece uma mensagem clara; ainda é possível escolher uma foto da galeria e voltar. | ✅ |
| AV-04 | Alterne entre as abas Despesas, Família e Perfil. | A navegação funciona; as abas ainda vazias mostram um estado informativo, sem travar. | ✅ |
| AV-99 | Na aba Despesas, confira o botão de escanear e toque nele; volte e alterne para Família e depois Perfil. No Perfil, toque em **Sair** e cancele o aviso; volte para Despesas. | O botão de escanear aparece só em Despesas e abre o scanner como antes; em Família e Perfil ele não cobre o conteúdo; no Perfil, **Sair** aparece inteiro e abre o aviso; ao voltar para Despesas, o botão reaparece. | ⏳ |

### 5.2 Cadastro manual e edição

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-05 | Toque em adicionar manualmente e salve uma despesa com valor, data e categoria. | A despesa aparece na lista e o total é atualizado. | ✅ |
| AV-06 | Tente salvar com valor vazio, valor inválido e data vazia. | Cada campo mostra uma mensagem em português; nada é salvo até corrigir. | ✅ |
| AV-07 | Digite um valor com vírgula decimal, por exemplo `12,34`. | O valor é salvo como R$ 12,34, sem arredondamento errado. | ✅ |
| AV-08 | Abra uma despesa, edite o valor e salve. | O detalhe e a lista mostram o valor novo. | ✅ |
| AV-09 | Exclua uma despesa e use Desfazer no aviso. | A despesa some da lista e volta ao desfazer; a confirmação não apaga outra despesa. | ✅ |
| AV-53 | Adicione dois itens a uma despesa manual, edite a quantidade de um (inclusive uma fração, como `1,5`), remova o outro, salve e reabra a despesa. | Os itens e as quantidades persistem; subtotal e soma são atualizados; o total da nota não muda sozinho; remover um item não apaga os demais. | ✅ |
| AV-56 | Abra o detalhe de uma despesa com itens e de outra sem itens. | A primeira lista os itens com quantidade, valor unitário, subtotal e a soma; a segunda não mostra a seção Itens. | ✅ |
| AV-57 | Abra "Editar despesa" numa despesa com dez itens, altere um campo, role até o fim e salve. | Os botões Salvar e Cancelar ficam alcançáveis; ao salvar, a alteração aparece na lista e no detalhe. | ✅ |
| AV-58 | Abra o app, entre em "Adicionar manualmente", toque em "Usar localização atual", negue a permissão e salve. Depois repita e permita. | Nenhum pedido aparece ao abrir o app; antes do diálogo do sistema aparece a explicação do OnCheck; ao negar, aparece uma mensagem e a despesa é salva sem local; ao permitir, o campo Local é preenchido com o endereço. | ✅ |
| AV-59 | Com a localização do aparelho desligada e depois sem internet, toque em "Usar localização atual". | Aparece uma mensagem em português em cada caso e o formulário continua utilizável. | ✅ |
| AV-60 | Toque em "Buscar endereço", digite um endereço, escolha um resultado; depois toque em limpar e salve. | O resultado preenche o Local; uma busca sem resposta mostra "não encontrado" sem apagar o texto; limpar esvazia o campo; salvar sem local funciona. | ✅ |
| AV-61 | Abra o detalhe de uma despesa com local por localização atual, de uma com local digitado e de outra sem local. | A primeira abre o app de mapas no ponto ao tocar no local; a segunda mostra o local sem ação de mapa; a terceira não mostra "Local". Sem app de mapas, aparece uma mensagem. | ✅ |
| AV-63 | Toque e segure uma despesa na lista, marque outra e confirme a exclusão; depois use "Desfazer". Repita cancelando o diálogo, voltando pelo sistema, trocando de aba e mudando o filtro. | O modo mostra checkbox em cada linha e a lixeira alinhada ao botão de escanear; o diálogo mostra "1 nota" ou "2 notas" conforme a seleção; cancelar não altera nada; confirmar remove o lote e "Desfazer" restaura todas; sair ou filtrar encerra o modo. | ✅ |
| AV-97 | Na aba Despesas, toque em **Lixeira**. Exclua uma despesa, abra a lixeira de novo, toque e segure, marque outra e cancele o diálogo. Repita confirmando **Excluir permanentemente**. Com a conta sincronizada, apague de vez no modo avião e depois sincronize. | A lixeira só mostra despesas já excluídas, com a data e os dias restantes. Cancelar não tira nada. Confirmar some com as selecionadas e elas não voltam para a lista. Sem rede, nada volta para a lista e o indicador fica pendente ou em erro; com rede, a exclusão permanente não reaparece depois de sincronizar de novo. | ✅ |

### 5.3 Escanear recibo e revisar com IA

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-10 | Abra o scanner, permita a câmera e fotografe um recibo fictício. | A imagem é capturada e a tela mostra a etapa da análise. | ✅ |
| AV-11 | Escolha um recibo fictício pela galeria. | A análise começa e chega à revisão preenchida. | ✅ |
| AV-12 | Confira estabelecimento, valor, data e categoria na revisão. | Os campos batem com o recibo; a categoria está entre as disponíveis. | ✅ |
| AV-13 | Abra a foto da nota e o texto reconhecido na revisão. | A foto abre em tamanho maior; o texto do OCR pode ser expandido para conferência. | ✅ |
| AV-14 | Salve a revisão. | A despesa aparece na lista, com a origem "escaneada" e a foto vinculada. | ✅ |
| AV-15 | Desligue a internet e escaneie um recibo com texto legível. | A revisão abre com o aviso de que a IA não analisou e com estabelecimento, valor, data e categoria lidos no próprio aparelho; tudo continua editável. | ✅ |
| AV-16 | Use um recibo em que a IA não encontre algum campo. | O campo fica vazio ou com baixa confiança destacada; o app não inventa um valor. | ✅ |
| AV-17 | Escaneie um recibo num aparelho em que a IA seja recusada (emulador com o APK de release, aparelho sem Play Services) ou falhe. | Com texto legível, a revisão abre com os campos lidos no aparelho e o mesmo aviso do AV-15. Sem texto legível (uma foto sem texto, por exemplo), aparece "Não foi possível ler a nota automaticamente", com "Tentar novamente" e "Preencher manualmente"; nenhum campo é inventado. | ✅ |
| AV-54 | Escaneie um recibo fictício com produtos e confira a seção Itens na revisão. | Os itens aparecem com nome, quantidade e valor unitário; é possível editar e remover antes de salvar; a soma é só referência e o total da nota continua o valor lido. | ✅ |
| AV-55 | Use uma nota sem itens legíveis ou uma resposta da IA sem itens. | A seção mostra "Nenhum item adicionado."; os campos gerais lidos continuam preenchidos; nenhum item é inventado e a despesa pode ser salva. | ✅ |

### 5.4 Categorias

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-18 | Abra o gerenciador de categorias e crie uma categoria. | A categoria aparece no filtro e no formulário de despesa. | ✅ |
| AV-19 | Tente criar uma categoria vazia, com 41 caracteres ou com nome repetido. | O app recusa com mensagem em português; a categoria válida anterior continua intacta. | ✅ |
| AV-20 | Exclua uma categoria com despesas e confirme. | As despesas migram para Outros (ou para a primeira restante, se Outros for excluída) e a tela avisa o destino. | ✅ |

### 5.5 Histórico, dashboard e busca

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-21 | Abra o dashboard e troque o mês. | O total, a comparação com o mês anterior e o gráfico por categoria mudam para o mês escolhido; sem despesas, aparecem os estados vazios. | ✅ |
| AV-22 | Abra o Histórico e confira o agrupamento por dia, semana e mês. | As despesas aparecem em ordem cronológica, agrupadas corretamente; tocar em uma despesa abre o detalhe; sem despesas, a tela mostra o estado vazio. | ✅ |
| AV-23 | Busque por estabelecimento, observação e local. | A lista filtra após pausa curta sem travar a digitação; termos inexistentes mostram estado vazio de filtros e limpar a busca volta a lista completa. | ✅ |
| AV-24 | Combine filtro de categoria, período e busca, remova chips individuais e toque em "Limpar tudo". | Os filtros funcionam juntos e aparecem como chips removíveis; remover um chip preserva os demais e "Limpar tudo" restaura a lista e a ordenação padrão. | ✅ |
| AV-62 | No Histórico, filtre por mês e por intervalo inclusivo (inclusive tentando data final antes da inicial) e alterne entre "Mais recentes" e "Maior valor". | Mês e intervalo respeitam os limites das datas; intervalo inválido exibe aviso e desabilita "Aplicar"; "Maior valor" exibe lista plana em ordem decrescente sem cabeçalhos de data. | ✅ |
| AV-25 | Exporte a lista filtrada em CSV e abra no Excel em português. | O arquivo abre com acentos, separador `;` e valores corretos. | ✅ |

### 5.6 Contas e sincronização

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-26 | No "Bem-vindo", toque em **Criar conta** (ou, no Perfil de visitante, em **Entrar ou criar conta** e depois em **Não tem conta? Criar conta**). Preencha e-mail, confirmação do e-mail e uma senha que cumpra o checklist. | A tela "Criar conta" abre; o botão só habilita com tudo válido. Com a confirmação de e-mail ligada no servidor (estado atual, ADR 0004), aparece a tela "Confirme seu e-mail" com o botão de reenvio; abra o link recebido, volte ao app, toque em **Ir para entrar** e entre: a Home abre e o Perfil mostra o e-mail e "E-mail verificado". Se o app mostrar "Muitas tentativas" ou "O limite de e-mails foi atingido", aguarde alguns minutos e tente de novo. | ⏳ |
| AV-27 | Depois de entrar, feche e reabra o app. | A sessão continua e o Perfil mostra a conta, sem pedir login de novo. | ✅ |
| AV-28 | Crie uma despesa logado e toque em **Sincronizar agora**. | A despesa e as categorias sobem para o Supabase; a mensagem de sucesso aparece e a despesa continua na lista. | ✅ |
| AV-29 | Entre na mesma conta em outro aparelho (ou depois de limpar os dados) e sincronize. | As despesas e categorias sincronizadas aparecem; itens da nota e foto do recibo não são transferidos. | ✅ |
| AV-30 | Edite uma despesa sem internet, volte a ficar online e toque em **Sincronizar agora**. | A alteração é enviada uma vez, sem duplicar a despesa; nada é perdido. | ✅ |
| AV-31 | Toque em **Sair** no Perfil e escolha **Sair e apagar os dados**; confirme o segundo aviso. | O app volta ao modo visitante e apaga as despesas e categorias locais; o que já estava sincronizado continua na conta e volta ao sincronizar. | ✅ |
| AV-64 | Entre com uma segunda conta e sincronize. | A segunda conta não vê as despesas nem as categorias da primeira; o RLS isola os dados. | ✅ |
| AV-65 | Crie uma despesa como visitante e entre na conta. No diálogo, toque em **Agora não**. Feche e abra o app. Depois toque em **Sincronizar agora**. | O diálogo diz "Encontramos 1 despesa neste aparelho. Enviar para sua conta?". **Agora não** deixa a despesa na lista e não a envia. Reabrir o app já logado não mostra o diálogo de novo. O login sozinho não envia. **Sincronizar agora** envia essa despesa. | ✅ |
| AV-94 | Crie duas despesas como visitante (e, se quiser, apague uma terceira antes de entrar). Entre na conta e toque em **Enviar**. | O diálogo mostra só as despesas que ainda aparecem na lista ("Encontramos 2 despesas neste aparelho. Enviar para sua conta?"). **Enviar** fecha o diálogo, mantém as despesas na lista e o indicador da Home chega a sincronizado. No Supabase, as duas linhas estão na conta. | ✅ |
| AV-95 | Repita o caminho do AV-94 com o modo avião ligado e toque em **Enviar**. Desligue o modo avião e toque em **Enviar** de novo. | Aparece uma mensagem em português, as despesas continuam na lista e nada é apagado. Com rede, o segundo **Enviar** conclui e o indicador chega a sincronizado. | ✅ |
| AV-67 | No Perfil de visitante, confira o selo e toque em **Entrar ou criar conta**. | O Perfil mostra "Modo visitante" e o atalho abre a tela de entrar; voltar leva ao Perfil. Nada é enviado à nuvem enquanto você é visitante. | ⏳ |
| AV-68 | Logado, toque em **Sair**. Confira o aviso e toque em **Cancelar**; repita escolhendo **Sair e apagar os dados** e cancelando na confirmação. | O aviso explica que os dados locais podem ser mantidos ou apagados. Cancelar em qualquer ponto não muda nada: você continua logado e as despesas continuam na lista. | ✅ |
| AV-69 | Logado com despesas, toque em **Sair** e escolha **Sair e manter os dados**. Entre de novo. Se a pergunta sobre as despesas deste aparelho aparecer, toque em **Enviar** (ou em **Agora não** e depois em **Sincronizar agora**). | O app vira visitante e as despesas continuam na lista; ao entrar de novo e enviar, elas não duplicam. | ✅ |
| AV-70 | Em "Criar conta", digite `ana` no e-mail, `anna@exemplo.com` na confirmação e saia de cada campo; depois corrija para `ana@exemplo.com` nos dois (a confirmação aceita maiúsculas e espaços nas pontas). | Cada campo mostra o erro em português ("Informe um e-mail válido…", "Os e-mails não são iguais."); os erros somem ao corrigir; o botão **Criar conta** fica desabilitado enquanto houver erro. | ⏳ |
| AV-71 | Em "Criar conta", digite a senha `abc`, depois `Abcdefg1`, depois `Abcdefg1@`; toque no olho. | O checklist (8 caracteres, maiúscula, minúscula, número, símbolo) e o medidor de força mudam a cada letra; só com os cinco itens o botão habilita; o olho mostra e oculta a senha. | ⏳ |
| AV-72 | Em "Entrar", toque em **Entrar** com os campos vazios; depois digite um e-mail que não existe com qualquer senha; depois ative o modo avião e toque em **Entrar**. | Os campos vazios mostram "Informe seu e-mail." e "Informe sua senha."; o e-mail inexistente mostra "E-mail ou senha incorretos."; sem rede aparece "Sem conexão…"; o botão mostra o indicador enquanto envia e não dispara duas vezes. | ⏳ |
| AV-73 | Em "Criar conta", use um e-mail que já tem conta. | Com a confirmação de e-mail ligada, o Supabase não revela que o e-mail existe: o app mostra "Confirme seu e-mail" como num cadastro novo. Com a confirmação desligada, aparece "Este e-mail já está cadastrado.". Em ambos os casos o app continua como visitante. | ⏳ |
| AV-74 | Em "Entrar", use uma conta criada mas ainda não confirmada e toque em **Entrar**; depois toque em **Reenviar e-mail de confirmação**. | Aparece "Confirme o e-mail antes de entrar." com o botão de reenvio. O reenvio mostra "Enviamos um novo e-mail…" e o botão passa a contar "Reenviar em 60 s", sem aceitar novo toque; se o provedor tiver atingido o limite, aparece "O limite de e-mails foi atingido…" e a contagem também começa. | ⏳ |
| AV-96 | Em **Entrar**, toque em **Esqueci a senha**. Envie com o e-mail vazio e depois com um e-mail que não tem conta. Com uma conta descartável, peça o link, abra-o neste aparelho, salve uma senha nova que cumpra o checklist e entre com ela. Abra o mesmo link outra vez. | O e-mail vazio mostra "Informe seu e-mail.". O e-mail sem conta mostra o mesmo texto de sucesso de um e-mail que tem conta ("Se este e-mail tiver uma conta…"), sem dizer se ele existe. O link abre "Nova senha"; senha fraca ou confirmação diferente não salva. A senha nova entra; a antiga mostra "E-mail ou senha incorretos.". O link usado de novo mostra "Este link expirou ou não é mais válido" e **Pedir novo link**. | ⏳ |
| AV-66 | Logado, abra o Perfil, toque em **Gerenciar conta** e em **Alterar senha**. Tente com a senha atual errada, com uma nova senha fraca e com a própria senha atual; depois repita com uma senha nova válida. | A senha errada mostra "E-mail ou senha incorretos."; a fraca não passa do checklist; a igual à atual mostra "A nova senha precisa ser diferente da atual."; a válida mostra "Senha alterada", a sessão continua aberta e a próxima entrada usa a nova. | ✅ |
| AV-75 | Em **Entrar**, toque em **Entrar com Google** e escolha uma conta. | O seletor de contas abre. Ao escolher, a Home abre. No Perfil, o cartão Google diz que está vinculado. | ✅ |
| AV-76 | Em **Entrar**, toque em **Entrar com Google** e feche o seletor. | O formulário continua na tela, sem mensagem de erro. | ✅ |
| AV-77 | Entre com e-mail e senha. No Perfil, toque em **Vincular Google** e escolha a conta. | O cartão passa a dizer que o Google está vinculado. | ✅ |
| AV-78 | Entre só com Google e abra o Perfil. | O cartão explica que não dá para desvincular, porque seria a única forma de entrar. Não há botão de desvincular. | ✅ |
| AV-79 | Numa conta com e-mail e Google, toque em **Desvincular Google**. Cancele. Repita, digite a senha errada e depois a certa. | Cancelar não muda nada. A senha errada mostra "E-mail ou senha incorretos." e o Google continua vinculado. A senha certa desvincula, e a conta ainda entra com e-mail e senha. | ✅ |
| AV-80 | Ative o modo avião e toque em **Entrar com Google** (com o seletor já concluído, se ele abrir). | A mensagem é em português, o app não fecha e o formulário continua na tela. | ✅ |
| AV-81 | Entre com e-mail e senha, sem Google vinculado, e abra o Perfil sem ter definido nome nem foto. | Aparecem "Sem nome", o ícone de pessoa, o e-mail da conta e a data da última sincronização (ou "Ainda não sincronizado."). A tela não quebra. | ⏳ |
| AV-98 | Entre com Google numa conta sem nome e sem foto salvos e abra o Perfil. Feche e abra o app. Repita vinculando o Google a uma conta de e-mail ainda vazia; com nome ou foto já editados; com uma conta Google sem foto; e com uma conta só de e-mail. | A conta Google mostra o nome dela e, se houver foto, a foto no lugar do ícone. Os dois continuam depois de reabrir. Vincular preenche o que ainda estava vazio sem sair da tela. Nome ou foto já editados não mudam. Sem nome no Google, continua "Sem nome"; sem foto, continua o ícone. A conta só de e-mail não ganha nenhum dos dois. | ⏳ |
| AV-82 | Toque em **Editar nome**, salve em branco e depois salve um nome. | O branco mostra "Informe um nome." e o nome anterior continua. O nome válido passa a aparecer no lugar de "Sem nome". | ⏳ |
| AV-83 | Toque em **Escolher foto** (ou **Alterar foto**), ajuste o recorte e confirme. Repita em modo avião. | A foto nova aparece no círculo. Sem rede, a foto anterior permanece, a mensagem é em português e dá para tentar de novo. | ⏳ |
| AV-84 | Abra o Perfil como visitante. Depois entre, corte a rede e abra o Perfil de novo (ou toque em **Tentar novamente** se o carregamento falhou). | O visitante vê "Modo visitante" e **Entrar ou criar conta**, sem **Tentar novamente**. Sem cópia local, a falha logada mostra "Não foi possível carregar o perfil" e **Tentar novamente**, e você continua na conta. Com nome e foto já vistos nesta conta, o modo avião mantém os dois. Enquanto carrega a primeira vez, não aparece o nome da conta anterior. | ⏳ |
| AV-126 | Logado, abra o Perfil com nome e foto. Feche o app por completo e abra de novo. Repita em modo avião. Troque o nome, feche e abra: o valor antigo pode aparecer um instante e o novo entra em seguida. Saia e entre com outra conta. Saia e fique visitante. | Ao reabrir, nome e foto desta conta já estão na tela, sem esperar o download. Sem rede, os dois continuam. A outra conta não mostra o nome nem a foto da anterior, nem por um instante. Visitante não vê nome nem foto da conta. | ⏳ |
| AV-85 | Logado, abra o Perfil → **Gerenciar conta** → **Alterar e-mail**. Digite a senha atual errada, depois a certa e um e-mail novo válido (de uma caixa descartável). | A senha errada mostra "E-mail ou senha incorretos." e não envia. Com a senha certa, aparece "Confirme o novo e-mail" e o link chega ao endereço novo; o Perfil continua com o e-mail antigo até você abrir o link e confirmar. Voltar antes disso não muda nada. | ✅ |
| AV-86 | Na tela de alterar e-mail, tente um e-mail inválido, o próprio e-mail atual e um e-mail já usado por outra conta. | Os erros aparecem em português e o botão não envia; nada muda na conta nem na sessão. | ✅ |
| AV-87 | Com uma conta descartável e uma despesa sincronizada, abra Perfil → **Gerenciar conta** → **Excluir conta**. Marque a confirmação, digite a senha atual e toque em **Excluir conta**; no diálogo, cancele uma vez e depois confirme com **Excluir definitivamente**. | Cancelar no diálogo não chama o servidor nem apaga nada. Ao confirmar, o app volta ao modo visitante e a Home não mostra as despesas da conta. No painel do Supabase, `auth.users`, `profiles`, `categories`, `expenses` e os objetos em `avatars/<uid>/` da conta sumiram; as outras contas continuam intactas. | ✅ |
| AV-88 | Repita a exclusão com a senha errada e depois em modo avião, antes de confirmar o diálogo. | As mensagens aparecem em português; a sessão continua aberta e nenhum dado local ou remoto é apagado. | ✅ |
| AV-89 | Entre só com Google, abra **Gerenciar conta** e confira os cartões; em **Excluir conta**, marque a confirmação e feche o seletor Google; repita escolhendo a mesma conta; por fim, numa conta com duas opções Google, tente escolher a outra. | E-mail e senha mostram a explicação de que a ação é só para contas com e-mail e senha; fechar o seletor não mostra erro nem apaga; a mesma conta exclui e volta ao visitante; a conta diferente mostra "A conta Google escolhida não é a desta conta. Nada foi excluído." e mantém a sessão original. | ✅ |
| AV-90 | Num projeto sem a migration `20261214130000_delete_account.sql`, tente excluir uma conta descartável com a senha certa. | Aparece uma mensagem em português; a conta, a sessão e os dados locais continuam. Aplique a migration antes de avaliar a exclusão. | ✅ |
| AV-91 | Logado, com uma despesa ainda não sincronizada, olhe a Home e o Perfil. Salve outra despesa em seguida. | O texto diz "Pendente de sincronização". A lista continua editável. Depois da primeira sincronização, salvar dispara o envio sem um toque extra. | ⏳ |
| AV-92 | Com a conta já sincronizada uma vez, ative o modo avião e abra o Perfil. Toque em **Tentar novamente**. Desligue o modo avião e tente de novo. | Aparece "Não foi possível sincronizar" com a frase do erro, não só um ícone. **Tentar novamente** fica disponível. Com rede, a sincronização conclui e o texto passa a "Sincronizado". | ✅ |
| AV-93 | Sincronize uma despesa, apague-a em outro aparelho e sincronize de novo no primeiro. Edite a mesma despesa nos dois antes de sincronizar. | A exclusão some da lista e não volta. Das duas edições, fica a de horário mais recente no servidor. | ⏳ |

Os casos AV-26 a AV-30, AV-64 e AV-65 foram executados no APK de release 0.2.0 no emulador,
com o **Confirm email** desligado no projeto Supabase. Foram usadas duas contas de teste e uma
terceira conta criada pela API para conferir o RLS. Também foram verificados: despesa excluída e
restaurada, categoria criada, sincronizada e excluída no aparelho (o `deleted_at` remoto impediu
que ela voltasse) e edição feita sem internet, enviada no sync seguinte sem duplicar a despesa.
Limitações conhecidas da 0.2.0: a exclusão de categoria feita em outro aparelho não chegava ao
aparelho local e não havia sincronização automática. No build deste branch a exclusão lógica
propaga, e o sync automático começa depois da primeira sincronização manual. Itens da nota e foto
do recibo continuam sem subir. AV-92 passou no emulador em build de debug: no modo avião a Home
mostrou "Não foi possível sincronizar. Sem conexão. Verifique a internet e tente de novo." com
**Tentar novamente**, e o Perfil mostrou "Não foi possível sincronizar." nesse botão; com a rede
de volta o texto passou a "Sincronizado". AV-91 e AV-93 continuam sem execução. Nenhum dos três
foi executado no APK de release. AV-65 foi reaberto neste branch: o login agora pergunta antes de
enviar, e o que a 0.2.0 conferiu foi o envio só pelo botão. AV-65, AV-94 e AV-95 passaram no
emulador em build de debug. AV-65: o diálogo disse "Encontramos 1 despesa neste aparelho. Enviar
para sua conta?"; **Agora não** manteve a despesa pendente e não enviou; reabrir o app logado não
mostrou o diálogo; **Sincronizar agora** enviou e a Home chegou a "Sincronizado", com a despesa na
lista. AV-94: com duas despesas visíveis e uma terceira apagada antes de entrar, o diálogo disse
"Encontramos 2 despesas neste aparelho. Enviar para sua conta?"; **Enviar** fechou o diálogo, as
duas continuaram na lista e a Home chegou a "Sincronizado". A terceira não voltou. Depois de sair,
apagar os dados locais e entrar de novo, as duas voltaram na lista, então estavam na conta. O
painel do Supabase não foi aberto. AV-95: com o diálogo aberto, o modo avião fez **Enviar** mostrar
"Sem conexão. Verifique a internet e tente de novo.", sem fechar o diálogo e sem apagar as
despesas. Com a rede de volta, o **Enviar** seguinte mostrou "Não foi possível concluir. Tente de
novo." e o toque depois desse fechou o diálogo; a Home chegou a "Sincronizado" com as duas despesas
na lista. Nos três casos a primeira tentativa de envio com rede falhou uma vez com essa frase
genérica e a seguinte concluiu; a falha não apagou nada. Nenhum dos três foi repetido no APK de
release.
AV-97 passou no emulador em build de debug, com a conta já sincronizada e a migration
`20261216190000_expense_purged_at.sql` aplicada. A lixeira mostrou só despesas já excluídas, com a
data e "30 dias restantes". Marcar duas e cancelar **Excluir permanentemente** não tirou nenhuma.
Confirmar uma só tirou essa da lixeira e da lista; as outras continuaram. No modo avião, a exclusão
permanente de uma despesa que já estava na conta tirou o item da lixeira e da lista, e a Home ficou
em "Pendente de sincronização". Com a rede de volta, a Home chegou a "Sincronizado" e a despesa não
voltou. No banco remoto, as duas notas de teste ficaram com `deleted_at` e `purged_at`. A primeira
tentativa de envio depois da migration e depois do modo avião falhou uma vez com "Não foi possível
concluir. Tente de novo." e a seguinte concluiu. Não foi repetido no APK de release.
Os casos AV-01, AV-02, AV-26, AV-31 e AV-67 a AV-69 mudaram com o modo visitante formal e passaram no
emulador em build de debug; falta repeti-los no APK de release.
Os casos AV-26 e AV-70 a AV-74 passaram no emulador em build de debug, com a confirmação de e-mail
ligada e SMTP próprio. AV-26: o cadastro mostrou "Confirme seu e-mail", o link do e-mail foi aberto
e a entrada seguinte abriu a Home com "E-mail verificado" no Perfil (os e-mails foram para caixas
públicas do mailinator). AV-73: cadastrar de novo um e-mail confirmado mostrou "Confirme seu e-mail".
AV-74: "Confirme o e-mail antes de entrar.", reenvio com "Enviamos um novo e-mail…" e contagem de 60 s;
a mensagem de limite também foi vista, quando o provedor embutido ainda estava ativo. A página
`/confirmado` do link está em `docs/confirmado/index.html` e só abre depois do merge e de ativar o
GitHub Pages. Todos precisam ser repetidos no APK de release.
Os casos AV-75, AV-76 e AV-78 passaram no emulador em build de debug, com o SHA-1 de debug
cadastrado num cliente OAuth Android. AV-75: o seletor abriu, a Home abriu e o Perfil mostrou o
Google vinculado. AV-76: fechar o seletor manteve o formulário, sem mensagem de erro do Google.
AV-78: a conta só com Google explica que desvincular não está disponível e não mostra o botão.
AV-80: no modo avião o seletor abre, a conta é escolhida e o formulário mostra "Sem conexão.
Verifique a internet e tente de novo." sem fechar o app. AV-77: uma conta de e-mail entrou, vinculou
o Google e o cartão passou a dizer que está vinculado. AV-79: cancelar o diálogo não mudou nada; a
senha errada mostrou "E-mail ou senha incorretos." e manteve o vínculo; a senha certa desvinculou e
a mesma conta entrou de novo com e-mail e senha. O SHA-1 de release ainda precisa de outro cliente
Android. Sem o `GOOGLE_WEB_CLIENT_ID` no build, **Entrar com Google** mostra que o login não está
configurado.
No build de debug deste branch, o Perfil logado mostrou "Sem nome", o ícone de pessoa, o e-mail e
"Ainda não sincronizado." (AV-81). Nome em branco mostrou "Informe um nome." e um nome válido passou
a aparecer (AV-82). O Photo Picker abriu, o recorte quadrado apareceu e, ao confirmar, o envio
falhou com "Não foi possível concluir. Tente de novo." sem trocar o ícone (AV-83 parcial): o bucket
`avatars` ainda precisa da migration no projeto de avaliação. AV-84 (visitante e erro ao carregar)
não foi repetido nesta passagem. Tudo isso continua pendente no APK de release.
No build de debug deste branch, no emulador API 37, o Perfil gravou a cópia local depois da primeira
leitura. Fechar o app e abrir de novo mostrou o nome e a foto já na tela
(`capturas/fix-contas-cache-perfil/15-perfil-800ms.png`). Em modo avião, reabrir o Perfil manteve
os dois, sem o erro que os esconde (`capturas/fix-contas-cache-perfil/25-aviao-perfil-depois.png`).
**Sair e manter os dados** apagou `files/profile-display/` e o Perfil visitante mostrou só
"Modo visitante", sem o nome nem a foto da conta
(`capturas/fix-contas-cache-perfil/29-visitante-apos-sair.png`). Entrar na segunda conta Google
do emulador abriu o Perfil com o nome e a foto dessa conta; o nome e a foto da anterior não
apareceram (`capturas/fix-contas-cache-perfil/32-perfil-b-01.png`). A volta à conta original
também mostrou só o nome e a foto dela no primeiro quadro do Perfil
(`capturas/fix-contas-cache-perfil/36-perfil-a-01.png`). A exclusão da conta não foi feita no
emulador: as duas contas Google desta sessão não são descartáveis. AV-126 continua pendente no
APK de release.
No build de debug deste branch, com uma conta descartável em caixa pública, AV-66 e AV-85 passaram:
a senha atual errada, a nova igual à atual e os e-mails inválido, igual ao atual e já usado por
outra conta foram recusados em português; a troca de senha válida mostrou "Senha alterada" e a
entrada seguinte só aceitou a senha nova; a troca de e-mail mostrou "Confirme o novo e-mail" e o
Perfil manteve o endereço antigo. Antes de abrir os dois links de confirmação, o e-mail antigo
entrava e o novo não; depois, o novo entrou e o antigo falhou (AV-85). A sessão continuou aberta em
todos os casos. AV-68 e AV-69 passaram: cancelar nos dois avisos de saída não mudou nada; "Sair e
manter" voltou ao visitante com a despesa na lista e, ao entrar de novo e sincronizar, ela não
duplicou; "Sair e apagar" só apagou depois da segunda confirmação e a despesa sumiu (AV-31).
AV-88 e AV-90 passaram: senha errada e modo avião mostraram erro em português, e, sem a migration
`20261214130000_delete_account.sql` aplicada, a exclusão falhou com "Não foi possível concluir.
Tente de novo." mantendo conta, sessão e dados locais. A migration passou no pgTAP local
(`supabase test db`: 4 arquivos, 75 testes) e foi aplicada no projeto de avaliação; depois disso,
AV-87 passou: com uma conta descartável que tinha uma despesa sincronizada e foto de perfil,
cancelar no diálogo não apagou nada; confirmar voltou ao modo visitante, a Home ficou zerada e a
senha antiga não entrou mais. A consulta ao banco remoto mostrou zero linhas em `auth.users`,
`profiles`, `categories`, `expenses` e `storage.objects` para a conta, sem objeto órfão em
`avatars/<uid>/`. AV-89 passou com uma conta só Google: os cartões explicam que e-mail e senha não
estão disponíveis, fechar o seletor Google não apagou nada, e escolher a mesma conta excluiu e
voltou ao visitante; o caso de escolher outra conta Google ficou coberto só por teste unitário,
porque o emulador tem uma única conta Google. Tudo precisa ser repetido no APK de release.
AV-98 passou em parte no emulador, em build de debug deste branch. Na conta que só entra com
Google, abrir o Perfil mostrou o nome e a foto dessa conta no lugar de "Sem nome" e do ícone de
pessoa. Fechar o app e abrir de novo manteve os dois. Um nome editado na hora também continuou
depois de reabrir, com a mesma foto; o nome da conta Google não voltou por cima. Uma conta só de
e-mail, criada numa caixa pública e confirmada, abriu com "Sem nome", o ícone de pessoa e
"Escolher foto", e o cartão Google continuou "Não vinculado.". Tentar vincular a única conta
Google do emulador ficou na mesma tela, não preencheu nome nem foto e mostrou "Esta conta Google
já está vinculada a outro usuário.". O preenchimento ao vincular um Google que ainda não pertence
a ninguém, e o caso de uma conta Google sem foto, não rodaram: o emulador tem uma conta Google só,
já usada como único login, e essa conta tem foto. A conta Google original continuou com nome, foto
e vínculo depois disso. Não foi repetido no APK de release.
AV-99 passou no emulador em build de debug deste branch. Na aba Despesas o botão de escanear abriu
o scanner; em Família e Perfil ele não apareceu. No Perfil, o botão **Sair** ficou inteiro e abriu
o diálogo de saída, que foi cancelado. Ao voltar para Despesas, o botão reapareceu. Na Home, a
seleção múltipla de duas despesas de teste (criadas e excluídas em modo avião, com o banco local
restaurado depois) mostrou o botão de excluir no canto, pediu confirmação de "2 notas" e removeu o
lote com "2 notas excluídas" e **Desfazer**. Não foi repetido no APK de release.
AV-32, AV-34, AV-100 e AV-101 passaram no emulador em build de debug deste branch, com a
versão 9 do banco migrada da 8 sem perder as 6 despesas que já estavam na lixeira e com
notificações fictícias dos quatro tipos inseridas no banco local. Foram conferidos o sino com
contador 1, 3, 4 e sem contador, os filtros e o filtro vazio, marcar como lida abrindo a
despesa, deslizar com **Desfazer**, **Limpar tudo** cancelado e confirmado, a falha de
sincronização em modo avião sem duplicar, o erro em português ao tentar novamente sem rede, a
remoção da notificação ao sincronizar com sucesso e a exclusão de despesa terminando em
Snackbar sem criar notificação. O estado de erro de carregamento da lista foi coberto só por
teste unitário. Não foi repetido no APK de release; AV-33 e o agendamento real de prazos
dependem dos branches seguintes. O sino deixou de abrir a lista direto: ele abre o painel lateral
do roteiro de AV-32 e AV-34. No emulador, esse painel mostrou as cinco mais recentes; o toque num
prazo tirou a bolinha e abriu a despesa; convite abriu a aba Família; falha de sincronização abriu
a lista com **Tentar novamente**; **Marcar tudo como lido** zerou as bolinhas; **Ver todas as
notificações** abriu a lista completa. Deslizar, desfazer e limpar tudo não foram repetidos nessa
passagem.

AV-33 e AV-102 passaram no emulador API 37, em build de debug deste branch. O schema do banco
não mudou (continua na versão 9) e as categorias que já estavam na Home continuaram lá. Em
**Notificações**, **Lembretes** abriu com antecedência **1 dia** e os canais Prazos, Família e
Atividade desligados. Ligar **Prazos** mostrou a explicação, com **Permitir**, **Configurações de
notificação** e **Agora não**. **Permitir** abriu o pedido do sistema; negar deixou o canal
desligado e o app utilizável. Ligar de novo repetiu a explicação e o atalho. O atalho abriu as
notificações do OnCheck no sistema. Com a permissão concedida, **7 dias** e **Prazos** ligado
sobreviveram a fechar e abrir o app; **Família** e **Atividade** continuaram desligadas. Desligar
e ligar **Prazos** refletiu na hora. Os três canais já existiam no sistema (`oncheck_deadlines`,
`oncheck_family`, `oncheck_activity`), com descrição. Não foi repetido no APK de release. O
agendamento real continua em M6.23.

### 5.7 Notificações

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-32 | Na Home, confira o sino com o contador de não lidas e toque nele. No painel lateral, confira as recentes, toque em **Marcar tudo como lido** e depois em **Ver todas as notificações**. Na lista completa, filtre por convites, prazos, atividade e sincronização; deslize uma notificação da direita para a esquerda e toque em **Desfazer**; repita sem desfazer. Tente **Limpar tudo**, cancele e depois confirme. | O sino abre um painel pela direita com as notificações mais recentes e mostra o contador só enquanto houver não lidas. **Marcar tudo como lido** tira a bolinha de todas e zera o contador. **Ver todas as notificações** abre a lista completa; cada filtro mostra só o seu tipo e o filtro sem itens tem texto próprio; tocar numa notificação tira a bolinha dela e abre o destino (despesa ou a aba Família); deslizar remove com Snackbar **Desfazer**, que restaura a notificação, e **Limpar tudo** só apaga todas depois de confirmar. | ⏳ |
| AV-33 | No Android 13 ou mais novo, abra **Notificações**, toque em **Lembretes** e ligue **Prazos**. Se o sistema pedir permissão, negue. Ligue **Prazos** de novo. | O app explica que os lembretes não aparecem fora dele e oferece **Configurações de notificação**. Negar não impede de usar o resto do app. | ⏳ |
| AV-102 | Em **Lembretes**, escolha **7 dias**, ligue **Prazos** com a permissão concedida e deixe **Família** desligada. Feche o app e abra de novo. Toque em **Configurações de notificação**. | A antecedência continua **7 dias**, **Prazos** segue ligado e **Família** desligado. O atalho abre as notificações do OnCheck nas configurações do sistema. | ⏳ |
| AV-34 | No painel do sino ou na lista completa, toque em uma notificação de prazo ainda não lida. | A bolinha dessa notificação some, o contador diminui e o app abre a despesa correspondente. | ⏳ |
| AV-100 | Numa conta logada, ative o modo avião e toque em **Sincronizar agora** mais de uma vez; abra o centro e toque em **Tentar novamente** ainda sem rede. Depois desligue o modo avião e toque em **Tentar novamente**. | As tentativas offline geram uma única notificação de falha de sincronização, com o botão **Tentar novamente**; sem rede, o botão mostra o erro em português sem criar outra notificação; com a rede de volta, a sincronização conclui e a notificação some, zerando o contador. | ⏳ |
| AV-101 | Exclua uma despesa e confirme. | A exclusão continua aparecendo em Snackbar com **Desfazer** e não cria notificação no sino. | ⏳ |

AV-35, AV-103 e AV-104 passaram no emulador API 37, em build de debug deste branch, com a conta já logada. Na aba Família apareceram **Criar Nova Família** e "Você ainda não tem uma família.". Salvar sem nome mostrou "Informe o nome da família." e não criou nada. "CasaAzul" abriu o detalhe com **Você**, **Dono**, **Sair da família** indisponível e o texto "O único dono não pode sair da família.". **Editar** trocou o nome para "CasaNova". **Apagar família** cancelado manteve a família; confirmado voltou à lista vazia. A foto não foi escolhida nessa passagem (ficou o ícone sem foto); a cópia do JPEG está no teste de `FamilyPhotoStore`. Promover, rebaixar e remover com cota pendente precisam de um segundo membro, então o AV-41 continua para o branch de convites; a regra passou em `FamilyManageViewModelTest`. O schema não mudou (versão 10). Não foi repetido no APK de release. AV-111 também passou nesse emulador, em debug: toque longo abriu o modo com checkbox, **Selecionar todas** marcou as duas famílias, cancelar manteve as duas, confirmar mostrou "2 famílias" e tirou as famílias em que a conta é dona. O voltar do sistema encerrou o modo.

AV-36 e AV-112 foram conferidos no emulador API 37, em build de debug deste branch. **Convidar** abriu o diálogo com o código e "Válido por 7 dias.". **Compartilhar** abriu a folha do Android com o código e o link `oncheck://convite?code=`. O deep link e **Entrar com código** mostraram quem convidou e o nome da família, com **Aceitar** e **Recusar**. Aceitar com a mesma conta mostrou "Este usuário já faz parte da família." e o código continuou abrindo. Recusar mostrou "Convite recusado."; o mesmo código depois mostrou "Este convite foi recusado." e a lista continuou só com o dono. Um código inexistente mostrou "Convite não encontrado.". Sem conta, o link pediu para entrar. Depois de **Sair e manter os dados**, a segunda conta Google entrou, viu o mesmo modal, aceitou e a família abriu com ela como **Membro**. O mesmo código de novo mostrou "Este convite já foi usado.". O sino da segunda conta ficou vazio. De volta à conta que convidou, a lista mostrou o novo membro e o sino mostrou "Nova pessoa na família". O convite vencido passou em `FamilyRepositoryImplTest`; o emulador recusou mudar o relógio (`date: cannot set date: Operation not permitted`). O banco local foi para a versão 11. A função `resolve_family_invite` passou no pgTAP local; ela ainda não está aplicada no projeto Supabase remoto, então outro aparelho não resolve o código até essa migration subir. Não foi repetido no APK de release.

### 5.8 Família

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-35 | Na aba Família, toque em **Criar Nova Família**. Tente salvar sem nome; depois salve com um nome e, se quiser, uma foto. | Sem nome, nada é criado e aparece um aviso em português. A família entra na lista. No detalhe, você aparece como **Dono**. A foto, quando escolhida, aparece na família. | ⏳ |
| AV-103 | Abra a família e toque em **Editar**. Troque o nome e salve. | O detalhe e a lista mostram o nome novo. | ⏳ |
| AV-104 | Sendo o único dono, toque em **Sair da família**. Depois toque em **Apagar família**, cancele e confirme. | Sair fica indisponível e explica que o único dono não sai. Cancelar não apaga. Confirmar tira a família da lista. | ⏳ |
| AV-111 | Na aba Família, confira Lixeira, Histórico e o sino no canto oposto ao título. Fora do modo, **Selecionar tudo** não aparece. Toque e segure uma família: o botão surge à direita, entre **Criar Nova Família** e a lista. Toque nele e cancele **Excluir selecionadas**. Repita confirmando. Volte pelo sistema no meio da seleção. Em Despesas, segure uma nota: **Selecionar tudo** surge no mesmo lugar, à direita, acima das notas, e some ao sair do modo. | O modo mostra um checkbox em cada família. Cancelar não apaga nada. Confirmar tira da lista só as famílias em que você é dono. Voltar encerra o modo. Os três botões do topo abrem a mesma lixeira, o histórico e o painel de notificações. | ⏳ |
| AV-36 | Na gestão da família, toque em **Convidar**. Confira o código e "Válido por 7 dias.". Toque em **Compartilhar**. Em outra conta (saia sem apagar os dados), abra `oncheck://convite?code=` ou use **Entrar com código** e toque em **Aceitar**. Volte à conta que convidou e abra o sino. | O convite mostra o código. A segunda conta vê quem convidou e o nome da família e, ao aceitar, a família aparece com ela como membro. O criador vê o novo membro e a notificação "Nova pessoa na família". O mesmo código de novo diz "Este convite já foi usado." | ⏳ |
| AV-112 | Recuse um convite. Abra um código que não existe. Abra o convite da própria conta. Sem entrar, abra o mesmo link. | Recusar mostra "Convite recusado." e não adiciona membro; o mesmo código depois diz "Este convite foi recusado." Código inexistente diz "Convite não encontrado." A própria conta vê "Este usuário já faz parte da família." e o código continua válido. Sem conta, o app pede para entrar e não cria família. | ⏳ |
| AV-113 | Na aba Família, com uma família criada por você e outra aceita por convite, toque em **Criadas por Mim**, depois em **Criadas por Outros** e depois em **Todas**. | **Criadas por Mim** mostra só a família que você criou. **Criadas por Outros** mostra só a que veio do convite. **Todas** mostra as duas. Um filtro sem resultado mostra "Nenhuma família neste filtro." | ⏳ |
| AV-114 | Abra uma família só com você. Confira nome, foto, **Você**, o papel, **Despesas ativas** e o saldo. Volte e abra outra família. | O detalhe mostra os dados da família aberta. Sem outro membro, a lista traz só você. Sem despesa, aparece "Nenhuma despesa ativa." e o saldo fica **A pagar: R$ 0,00** e **A receber: R$ 0,00**. A segunda família não mostra dados da primeira. | ⏳ |
| AV-115 | Sem conta, abra a aba Família. Toque em **Entrar**, autentique-se e volte à aba. | O visitante lê que a Família exige conta e vê **Entrar**, sem erro de rede e sem botão de criar. Depois do login, a aba mostra a lista, os filtros e **Criar Nova Família**. | ⏳ |

AV-113, AV-114 e AV-115 passaram no emulador API 37, em build de debug deste branch. A lista mostrou **Todas**, **Criadas por Mim** e **Criadas por Outros**. A família já existente ficou em **Criadas por Mim**; **Criadas por Outros** mostrou "Nenhuma família neste filtro.". O detalhe mostrou nome, foto, **Você** / **Dono**, o outro membro como **Membro**, "Nenhuma despesa ativa." e o saldo zerado. Sem conta, a aba explicou que a Família exige conta e **Entrar** abriu o login; depois de entrar com Google, a lista, os filtros e **Criar Nova Família** voltaram. Não havia segunda família criada por outra pessoa neste aparelho; o convite aceito em **Criadas por Outros** ficou no teste da lista. O filtro por categoria não aparece, porque família e despesa compartilhada não têm categoria. Não foi repetido no APK de release.

| AV-37 | No detalhe da família, toque em **Nova despesa**. Tente salvar sem título e sem valor. Salve com título, valor, data e prazo. Divida igual, por valores e por percentual. Tire um participante e tente tirar o último. Na revisão de uma nota, toque em **Dividir com a família** e volte sem salvar. | Sem título ou valor, nada é criado e aparece um aviso em português. A despesa entra em **Despesas ativas**. As cotas somam o total; na divisão igual o centavo restante vai para os primeiros e o texto diz isso. Soma ou percentual que não fecha é recusado. O último participante não sai. A revisão leva o estabelecimento, o total e a data; voltar não grava a despesa pessoal. | ⏳ |
| AV-38 | Abra a despesa dividida e toque em **Registrar pagamento**. Cancele a confirmação. Registre de novo, com um comprovante. Abra o detalhe. Toque na miniatura. Com a segunda conta da mesma família, saia sem apagar os dados, entre e abra o detalhe. Sem rede, registre outro pagamento com comprovante. | Cancelar não grava. Depois de confirmar, o detalhe mostra quem pagou, a cota de quem pagou como paga e as demais pendentes. A miniatura do comprovante aparece; o toque abre o original. A segunda conta também abre o comprovante. Sem rede, o pagamento fica gravado e a miniatura local aparece. O saldo **A pagar** e **A receber** acompanha as cotas. | ✅ |
| AV-117 | No detalhe de uma despesa com comprovante, toque em **Excluir**, cancele e depois confirme. | Cancelar conserva a despesa e o comprovante. Confirmar tira a despesa da lista. O comprovante não reabre. | ✅ |
| AV-116 | Depois do pagamento, abra o sino na conta de quem pagou. Com a segunda conta da mesma família, saia sem apagar os dados, entre e abra o sino. Toque no aviso. | Quem pagou não recebe o aviso da própria despesa. A outra conta vê o título, o valor da parte e o prazo. O toque abre o detalhe dessa despesa. | ⏳ |
| AV-39 | No detalhe da família, toque em **Nova despesa**. Tente salvar sem valor e, com valor, sem título. Escolha **Cada um paga a sua**, informe o valor por pessoa, a data e o prazo. Tire um participante e tente tirar o último. Salve. Cancele a confirmação do pagamento e registre de novo, com um comprovante se quiser. Com a segunda conta da mesma família, saia sem apagar os dados, entre e registre a outra parte. Abra o sino nas duas contas. Crie outra despesa deste modo com prazo de ontem e reabra o detalhe. | Sem valor ou título, nada é criado e aparece um aviso em português. O último participante não sai. O detalhe mostra o modo, o valor por pessoa, o prazo, "N de M pagaram", quem pagou e quem falta. Cada conta registra só a própria parte. Cancelar não grava. Depois das duas partes, o ciclo fica **Paga**. O criador vê o aviso de cada pagamento do outro membro. Quem ainda deve recebe o lembrete na véspera e o aviso de prazo encerrado. Reabrir o detalhe não duplica o aviso. | ✅ |
| AV-40 | Em **Lembretes**, ligue **Prazos**. Crie uma despesa da família com prazo de ontem e uma cota ainda pendente. Volte à aba Família. Depois pague essa cota. | O detalhe mostra o selo **Atrasada** e a aba Família mostra a contagem da pendência. Depois do pagamento, o selo e a contagem somem. Com **Prazos** ligado, o lembrete local fica agendado; negar a permissão de notificação não trava o app. | ⏳ |
| AV-41 | Tente remover um membro com cota pendente. | A remoção é bloqueada com explicação; sem pendência, funciona. | ⏳ |
| AV-42 | Na família, crie uma despesa **Mensal** com dia de vencimento ainda por vir. Abra o detalhe de novo. | A competência é o mês atual e o prazo cai nesse dia. Abrir de novo não cria outra linha da mesma competência. | ⏳ |
| AV-118 | Na despesa mensal em que um paga por todos, escolha **Só o criador**, salve e entre com a outra conta da família. Volte e escolha **Membros específicos** sem se incluir. | A outra conta vê quem pode registrar e não consegue registrar o pagamento. Ela também não se coloca sozinha na lista. | ⏳ |
| AV-119 | Na despesa mensal, toque em **Pausar** e confira o histórico. Toque em **Retomar**. Depois **Encerrar** e confirme. | Pausar não apaga os ciclos e a lista mostra **Mensal · Pausada**. Retomar volta a permitir o próximo ciclo. Encerrar mantém o histórico, mostra **Encerrada** e não oferece retomada. | ⏳ |

AV-42, AV-118 e AV-119 passaram no emulador API 37, em build de debug deste branch, com as duas contas Google do aparelho. **Nova despesa**, **Mensal**, dia 25 e **Só o criador** gravou "RecorrenciaDez". O detalhe mostrou **Data: 12/2026**, **Prazo: 25/12/2026**, **Mensal · dia 25** e o histórico com uma linha **12/2026 · Aberta**. Reabrir não criou outra competência. **Pausar** manteve o histórico e a lista mostrou **Mensal · Pausada**. **Retomar** voltou a **Mensal · dia 25**. **Encerrar** pediu confirmação; depois o detalhe e a lista mostraram **Mensal · Encerrada**, o histórico continuou com a competência de dezembro e **Retomar** não apareceu. O banco local subiu da versão 11 para a 12 e as despesas que já existiam permaneceram. Em "PermissaoDez", mensal com dia 28 e **Só o criador**, a segunda conta abriu o detalhe depois de **Sair e manter os dados**: viu **Quem pode registrar** e **Só o criador**, sem a escolha da permissão, sem **Pausar** e sem **Encerrar**, e no lugar de **Registrar pagamento** leu "Você não pode registrar este pagamento." (`capturas/feat-familia-recorrencia/26-segunda-conta-bloqueada.png`). O criador voltou, escolheu **Membros específicos**, marcou só a si mesmo e salvou. A segunda conta viu **Membros específicos**, continuou sem **Registrar pagamento** e sem lista para se incluir (`34-segunda-conta-especificos.png`). Não foi repetido no APK de release.

AV-37 e AV-38 passaram no emulador API 37, em build de debug deste branch, com a conta já logada e dois membros na família. **Nova despesa** sem valor mostrou "Informe o valor da despesa."; com valor e sem título, "Informe o título da despesa.". "Mercado" de R$ 1.010,01 dividiu igual em R$ 505,01 e R$ 505,00, com o texto do centavo restante. "Padaria" de R$ 0,10 fechou 40% e 60% em R$ 0,04 e R$ 0,06; 40% e 50% mostrou "O percentual deve fechar 100%.". Por valores, 0,04 e 0,05 mostrou "A soma das cotas deve ser igual ao total."; 0,01 e 0,00 em "Feira" gravou. Tirar um participante deixou o valor com quem ficou; tirar o último mostrou "Informe ao menos um participante.". Na revisão manual, **Dividir com a família** abriu o formulário com "Farmacia" e 25,00. Numa nota lida no emulador, o mesmo botão abriu o formulário com "MERCADO CENTRAL" e 31,40. Voltar e cancelar não criou despesa pessoal nem essas despesas na família. Cancelar a confirmação do pagamento não gravou. Sem foto, o detalhe de "Mercado" mostrou **Pago por Você**, a cota de quem pagou **Paga** e a outra **Pendente**, com **A receber: R$ 505,00**. Com comprovante, o detalhe de "Padaria" mostrou a foto. O sino de quem pagou continuou só com o convite antigo. AV-116 passou na segunda conta do mesmo aparelho, depois de **Sair e manter os dados**: o sino mostrou o nome de quem pagou, "registrou Padaria, sua parte é R$ 0,06. Vence em 20/12/2026." e o mesmo formato para "Mercado" com R$ 505,00. O toque abriu o detalhe de "Mercado", com **A pagar: R$ 505,00** e a cota dessa conta pendente. No diálogo depois do login, **Agora não** deixou a despesa pessoal só no aparelho. O comprovante da M6.16 ficava só neste aparelho. A M6.18 passa a enviá-lo ao bucket privado. Não foi repetido no APK de release.

AV-38 e AV-117 da M6.18 foram conferidos no emulador API 37, em build de debug deste branch. "ComprovanteNuvem" de R$ 12,50, com a foto de exemplo, mostrou a miniatura e o toque abriu o original. O caminho gravado foi `<familyId>/<paymentId>.jpg` no bucket privado `receipts`. Depois de **Sair e manter os dados**, a segunda conta abriu a mesma despesa: a miniatura local tinha sido apagada antes do login, o arquivo voltou ao aparelho e o original abriu. Em modo avião, "OfflineNuvem" de R$ 8,00 gravou o pagamento e a miniatura, com o caminho ainda local. **Excluir** e **Cancelar** manteve "ComprovanteNuvem" e o arquivo. Em "ApagarNuvem", confirmar apagou o arquivo local e o objeto remoto. Em "OfflineNuvem", confirmar voltou à lista da família e a despesa sumiu de **Despesas ativas**. Não foi repetido no APK de release.

AV-40 foi conferido em parte no emulador API 37, em build de debug deste branch. A família já existente mostrou o selo **Atrasada** no cartão e na despesa **Feira**, e a aba Família mostrou **1 pendência**. Com **Prazos** ligado, o toque na notificação **Prazo encerrado** abriu a despesa **Feira** (`capturas/feat-familia-prazos-notificacoes/12-toque-abre-feira.png`). Com a permissão revogada, o app abriu na Home, o worker de prazo terminou sem publicar notificação de sistema e a tela de Lembretes continuou utilizável (`13-sem-permissao.png` e `14-worker-sem-permissao.png`). O teste `DeadlineReminderRunnerTest` cobre `SkippedPermission`. Pagar a Feira para zerar o selo não foi repetido, para não alterar o dado da pessoa. Não foi repetido no APK de release.

AV-39 passou no emulador API 37, em build de debug deste branch, com duas contas na mesma família. Sem valor, **Salvar** mostrou "Informe o valor da despesa."; com valor e sem título, "Informe o título da despesa.". Em **Cada um paga a sua**, o campo passou a **Valor por pessoa**. "CadaUmHoje" de R$ 15,00 por pessoa, com prazo de hoje, abriu a escolha de participantes com o mesmo valor para os dois. Tirar o último mostrou "Informe ao menos um participante.". O detalhe mostrou **0 de 2 pagaram**. Cancelar a confirmação não gravou. Sem comprovante, a primeira conta ficou em **1 de 2 pagaram**, com a própria cota **Paga** e a outra **Pendente**. Depois de **Sair e manter os dados**, a segunda conta viu o mesmo indicador, registrou a própria parte e o detalhe passou a **2 de 2 pagaram** e **Paga**. "CadaUmOntem", com prazo de ontem e comprovante, mostrou a miniatura; o toque abriu o original, e a segunda conta também abriu a miniatura antes de pagar a parte dela. O sino da primeira conta mostrou a cobrança, o lembrete de "CadaUmHoje", o prazo encerrado de "CadaUmOntem" e o aviso de cada pagamento da outra conta. A segunda conta recebeu a cobrança, o lembrete e o prazo encerrado, sem o aviso do próprio pagamento. Reabrir o detalhe não criou outra linha. O seletor de data só oferece dia válido; prazo inválido e valor negativo foram recusados no teste automatizado. Não foi repetido no APK de release.

### 5.9 Compartilhamento e configurações

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-43 | No detalhe de uma nota, com conta, toque em **Compartilhar**, depois em **Criar link**. Copie o HTTPS e abra em outro navegador. No app, abra o mesmo endereço ou `oncheck://nota?token=`. | O link vale 7 dias e não contém o id da despesa. A página pede para abrir o OnCheck. A visualização mostra a nota, a foto se houver, e não oferece editar nem excluir. | ⏳ |
| AV-120 | Sem conta, abra o detalhe de uma nota e toque em **Compartilhar**. Depois abra um token inventado e um link revogado. | O visitante lê "Entre para compartilhar esta nota." Token inventado diz "Este link não é válido." Link revogado diz "Este link foi revogado." | ⏳ |
| AV-121 | Com conta, abra o link de outra nota e toque em **Importar para minhas despesas**. Gire a tela. Sem conta, abra o mesmo link. | A cópia aparece nas despesas com outro id; a original permanece. Girar não duplica. Sem conta, a tela pede **Entrar** e não importa. | ⏳ |
| AV-44 | No detalhe, toque em **Compartilhar**. Envie o cartão e, se houver, a foto. Cancele a folha. | O seletor do sistema abre com a imagem. O cartão mostra estabelecimento, valor, data e categoria. Sem foto, a opção da foto não aparece. Cancelar não mostra erro. | ⏳ |
| AV-45 | No Perfil, toque na engrenagem e em **Aparência**. Troque o tema entre Sistema, Claro e Escuro, volte à Home e feche o app. | A escolha persiste, vale no app inteiro e nenhuma tela fica ilegível. **Sistema** segue o tema do aparelho. | ✅ |
| AV-122 | No Android 12 ou mais novo, em Perfil > engrenagem > **Aparência**, ligue **Cor dinâmica**, confira a Home e o Perfil, desligue e feche o app. | A opção aparece; ligar e desligar muda as cores na hora; a escolha persiste; o texto continua legível no claro e no escuro. | ✅ |
| AV-123 | No Perfil, toque na engrenagem. Abra Conta, Aparência, Notificações, Dados e Sobre. Repita como visitante. | Cada seção mostra o estado atual e navega. O visitante vê **Visitante** em Conta e não vê troca de e-mail nem exclusão. | ✅ |
| AV-46 | Abra Configurações > Sobre. | A versão do app, as licenças de código aberto e a política de privacidade aparecem. | ✅ |
| AV-124 | Em Configurações > Dados, exporte o CSV, cancele o seletor e abra o arquivo. Cancele o apagar e depois confirme. Com conta, confira o sync e **Tentar novamente** se houver falha. | O CSV usa `;`. Cancelar o seletor não mostra erro. Cancelar o apagar mantém as despesas. Confirmar apaga só o aparelho e mantém a sessão. O sync aparece e permite tentar de novo. | ✅ |

AV-43, AV-120 e AV-121 foram conferidos no emulador API 37, em build de debug deste
branch. **Compartilhar** abriu o diálogo; **Criar link** mostrou o HTTPS
sem o id da despesa e "Válido até 29/12/2026." **Copiar** e a folha do sistema levaram o mesmo
endereço. Com o app fechado, `oncheck://nota?token=` abriu a visualização somente leitura, com
valor, data e categoria, sem editar nem excluir. **Importar para minhas despesas** criou outra
nota com id novo; a original permaneceu; girar a tela não duplicou. Token vazio ou inventado
mostrou "Este link não é válido." **Revogar** pediu confirmação; o mesmo link depois mostrou
"Este link foi revogado." Sem conta, o detalhe mostrou "Entre para compartilhar esta nota." e a
visualização mostrou a foto, "Entre para importar esta nota." e **Entrar**, sem importar. A
segunda conta importou o link de outra pessoa: a cópia ficou com outro id e outro dono; a
original permaneceu. A nota com recibo mostrou a foto na visualização, inclusive sem sessão,
depois da migration `20261222120000_shared_receipts_anon_read.sql`. A página
`https://914joseph.github.io/OnCheck/n/?t=` respondeu 200 enquanto o Pages apontava para este
branch e abriu o OnCheck. O mesmo token, com `expires_at` no passado, mostrou "Este link
expirou." O App Link verificado continua pendente: o intent-filter HTTPS não leva `autoVerify`,
`https://914joseph.github.io/.well-known/assetlinks.json` responde 404 e o domínio do pacote
ficou sem verificação. O APK de release também fica pendente.

AV-44 passou no emulador API 37, em build de debug deste branch. No detalhe de
**MERCADO CENTRAL** com foto, **Compartilhar** ofereceu cartão, foto e link. A folha
**Sharing image** mostrou o cartão com estabelecimento, **R$ 31,40**, **20/12/2026** e
**Alimentação** (`capturas/feat-compartilhar-imagem/06-folha-cartao-preview.png`). A foto
enviada foi o JPEG do recibo (`08-folha-foto.png`). Cancelar a folha voltou ao detalhe sem
mensagem de erro (`07-cancelar-cartao.png` e `09-cancelar-foto.png`). Depois do segundo envio,
`cache/share/` ficou só com o arquivo novo. Na despesa manual **fghfgh**, sem foto, o menu
mostrou só cartão e link (`16-menu-manual.png`); a folha mostrou o cartão
(`17-folha-cartao-manual.png`) e cancelar também não gerou erro. Depois de **Sair e manter os
dados**, o Perfil mostrou **Modo visitante** (`23-perfil-visitante.png`). Sem conta, o detalhe
com foto ofereceu cartão, foto e link (`26-menu-visitante.png`); a folha abriu o cartão
(`27-folha-cartao-visitante.png`) e o JPEG do recibo (`29-folha-foto-visitante.png`); cancelar
não mostrou erro (`28-cancelar-cartao-visitante.png` e `30-cancelar-foto-visitante.png`).
**Compartilhar link** mostrou "Entre para compartilhar esta nota." (`31-link-visitante.png`).
Na despesa manual, o menu ficou só com cartão e link (`32-menu-manual-visitante.png`) e a folha
abriu o cartão (`33-folha-cartao-manual-visitante.png`). A conta anterior voltou a entrar; no
diálogo das despesas deste aparelho, **Agora não** manteve as quatro notas na lista. O APK de
release fica pendente.

AV-45 e AV-122 passaram no emulador API 37, em build de debug deste branch, com a conta já
logada. No Perfil, **Aparência** abriu com **Sistema** selecionado e **Cor dinâmica** desligada
(`capturas/feat-configuracoes-tema/05-aparencia-padrao.png`). **Claro** pintou a tela e a Home
na hora, com o aparelho ainda em modo escuro (`06-tema-claro.png` e `07-home-claro.png`). Fechar
e abrir o app manteve o tema claro (`09-reaberto-claro.png`). **Escuro** voltou ao fundo escuro
(`10-tema-escuro.png`). Com **Sistema**, o app acompanhou o aparelho ao alternar claro e escuro
(`20-sistema-aparelho-claro.png` e `21-sistema-aparelho-escuro.png`). **Cor dinâmica** apareceu;
ligada, a Home e o Perfil mudaram de paleta e o texto continuou legível no claro e no escuro
(`12-home-dinamica-escuro.png`, `13-perfil-dinamica-escuro.png` e `15-home-claro-dinamica.png`).
Reabrir o app manteve **Claro** e a cor dinâmica ligada (`16-reaberto-dinamica.png`). No fim,
**Sistema** e a cor dinâmica desligada foram restaurados. O modo visitante não foi aberto nesta
passagem, para não encerrar a sessão da conta. O APK de release fica pendente.

AV-123 passou no emulador API 37 em build de debug deste branch. Com a conta logada, a
engrenagem do Perfil abriu Configurações (`capturas/feat-configuracoes-tela/12-perfil.png` e
`13-configuracoes.png`). Conta mostrou o e-mail e abriu **Gerenciar conta** (`35-conta.png`).
Aparência mostrou **Sistema** (`36-aparencia.png`). Notificações mostrou **3 dias, com lembrete
ligado** (`37-notificacoes.png`). Dados mostrou **Pendente de sincronização** (`14-dados.png`).
Sobre mostrou **Versão 1.0.0-dev** (`26-sobre.png`). O botão solto **Aparência** não está mais
no Perfil. Depois de **Sair e manter os dados**, o Perfil mostrou **Modo visitante**
(`38-perfil-visitante.png`). O hub mostrou **Visitante** em Conta e **Só neste aparelho** em
Dados (`39-configuracoes-visitante.png`). Conta abriu **Entrar**, sem troca de e-mail nem
exclusão (`40-conta-visitante.png`). Aparência, Notificações, Dados e Sobre abriram
(`41-aparencia-visitante.png`, `42-notificacoes-visitante.png`, `43-dados-visitante.png` e
`44-sobre-visitante.png`). Dados do visitante não mostrou botão de sync. A Home manteve
**R$ 107,24**. A conta voltou a entrar; no diálogo das despesas deste aparelho, **Agora não**
manteve as quatro notas (`47-conta-restaurada.png`). O APK de release fica pendente.

AV-46 passou no emulador API 37, em build de debug deste branch. Sobre mostrou `1.0.0-dev`,
igual a `BuildConfig.VERSION_NAME` (`26-sobre.png`). **Licenças de código aberto** listou as
bibliotecas, inclusive ML Kit, Firebase e Supabase (`27-licencas.png` e `29-licencas-fim.png`).
O toque abriu o texto Apache-2.0 e o MIT empacotados (`28-licenca-compose.png` e
`30-licenca-supabase.png`). **Política de privacidade** abriu o documento local, com o envio ao
Google e ao Supabase (`31-privacidade.png`). Com o modo avião ligado, versão, licença e política
continuaram abrindo (`32-sobre-offline.png`, `33-licenca-offline.png` e
`34-privacidade-offline.png`). O APK de release fica pendente.

AV-124 passou no emulador API 37, em build de debug deste branch, com a conta já logada.
**Exportar CSV** abriu o seletor com `despesas-2026-12-22.csv` (`15b-seletor-csv.png`). Cancelar
o seletor voltou a Dados sem erro (`16-cancelar-seletor.png`). O arquivo gravado tinha BOM,
`;` e as quatro despesas vivas, da mais recente para a mais antiga (`17-csv-salvo.png`).
**Apagar dados deste aparelho** abriu o diálogo próprio (`19-dialogo-apagar.png`). **Cancelar**
manteve as quatro pendências (`20-cancelar-apagar.png`). **Sincronizar agora** falhou e mostrou
**Tentar novamente** (`21-sync-agora.png` e `22-tentar-novamente.png`). Confirmar o apagar
mostrou "Dados deste aparelho apagados.", desabilitou **Exportar CSV** e manteve a sessão
(`23-apos-apagar.png`). Ao reabrir, a sincronização trouxe de volta o que já estava na nuvem
(`24-home-apos-apagar.png`). O banco, os recibos e os comprovantes de antes do teste foram
restaurados; a Home voltou a **R$ 107,24** (`25-home-restaurada.png`). Como visitante, Dados
mostrou **Só neste aparelho**, sem botão de sync, com exportar e apagar disponíveis
(`43-dados-visitante.png`). O APK de release fica pendente.

### 5.10 Qualidade e casos de borda

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-47 | Gire o aparelho durante a revisão e durante a lista. | O estado não é perdido; o layout continua utilizável. | ✅ |
| AV-48 | Aumente a fonte do sistema para 200% e abra as telas principais. | Nenhum texto essencial fica cortado; os botões continuam alcançáveis. | ⏳ |
| AV-49 | Ative o TalkBack e percorra o fluxo de cadastro manual e o scanner. | Os controles têm rótulos e a ordem de foco faz sentido. | ⏳ |
| AV-50 | Use o app no escuro e no claro. | Contraste suficiente; nenhuma tela branca inesperada. | ✅ |
| AV-51 | Feche o app pelo recente e abra de novo no meio de uma revisão. | O comportamento é previsível: ou o estado é restaurado, ou o app volta para uma tela segura sem perder despesas salvas. | ✅ |
| AV-52 | Instale uma versão nova por cima da anterior e abra. | Os dados locais continuam; a versão exibida em Sobre é a nova. | ✅ |

AV-52 passou no emulador API 37, em build de debug deste branch. Com `1.0.0-dev` instalado, a
Home mostrava **R$ 107,24** (`capturas/feat-configuracoes-tela/48-home-antes-av52.png`). O APK
`1.0.1-av52` (`versionCode` 2) foi instalado por cima. A Home manteve **R$ 107,24**
(`49-home-apos-av52.png`) e Sobre mostrou `1.0.1-av52` (`50-sobre-av52.png`). Em seguida o APK
padrão do branch, `1.0.0-dev`, voltou a ser instalado; os dados continuaram
(`51-home-apk-branch.png`) e Sobre voltou a `1.0.0-dev` (`52-sobre-apk-branch.png`). O APK de
release fica pendente.

### 5.11 Eventos

Enquanto M9 não estiver na release, estes casos ficam pendentes. A ausência da tela no APK
atual não é falha. O contrato está na seção 2.6 do roadmap.

| ID | Passos | Resultado esperado | Estado |
|---|---|---|---|
| AV-103 | Na aba Despesas, toque em **Eventos**. Sem conta, crie um evento com nome e datas. Feche o app e abra de novo. | O evento aparece na lista. O detalhe mostra previsto, arrecadado e gasto zerados. O evento continua lá depois de reabrir. | ⏳ |
| AV-104 | No detalhe do evento, toque em **Adicionar etapa**. Informe nome, valor previsto com vírgula e prazo. Edite a etapa e mude a situação. Na revisão, inclua uma despesa nessa etapa. | A etapa aparece com o previsto em reais. A soma usa o previsto onde não há nota e o valor da nota onde há. A diferença entre previsto e nota aparece, para mais ou para menos. | ⏳ |
| AV-105 | Na revisão, em **Incluir neste evento**, ligue a nota inteira ao evento e a uma etapa. No detalhe da despesa, confira o evento e a etapa, depois toque em **Desligar do evento**. Confira o total do mês antes e depois. | A despesa continua uma vez no total do mês, pela data dela. Desligar o evento não apaga a despesa. Apagar o evento ainda não está na tela; o repositório só desfaz o vínculo. | ⏳ |
| AV-106 | No detalhe do evento, toque em **Definir limites**. Informe um teto abaixo do valor da nota e uma meta. Na revisão, inclua a nota no evento. Depois, em **Registrar aporte**, grave um valor e, noutro aporte, uma foto. Confira o total do mês antes e depois do aporte. | O app avisa quanto passou do teto e salva a despesa. Sem teto, não há aviso. A meta sobe com o aporte. O aporte não entra no total do mês nem na lista de despesas. | ⏳ |
| AV-107 | Na Home, em **Limites do mês**, defina um limite mensal para uma categoria. Na revisão, lance uma despesa acima dele e confira o aviso. Salve, ligue a mesma nota a um evento e confira o gasto do limite. Depois registre um aporte, troque o limite e remova. | Sem limite, a revisão e a Home não avisam. Com estouro, o aviso diz quanto passou e a despesa é salva. A nota conta uma vez no limite do mês, mesmo ligada ao evento. O aporte não mexe nesse gasto. Remover tira o limite e a categoria permanece. | ⏳ |
| AV-108 | Crie um evento mensal de uma etapa e ligue uma nota. No detalhe, toque em **Encerrar** e confira previsto, arrecadado e gasto. Depois toque em **Abrir a próxima edição**. | Encerrar congela os três números. A próxima traz a etapa com a data um mês depois e sem o recibo. A lista mostra o intervalo novo. Evento único encerrado não mostra o botão. | ⏳ |
| AV-109 | Crie um evento pelo modelo Churrasco e apague uma etapa sugerida antes de confirmar. Sem internet, abra a lista de modelos. | As etapas que sobraram são as do evento. Os quatro modelos locais ainda aparecem. Nada é criado sem confirmar. | ⏳ |
| AV-110 | Com duas contas na mesma família, na conta do dono: aba **Família** → família → **Criar evento** → crie uma etapa "um paga por todos" → na aba **Despesas**, inclua uma despesa com foto neste evento → volte ao evento e toque em **Encerrar**. Na segunda conta, abra o mesmo evento. | O outro membro vê o evento e, em **Despesas incluídas**, a foto da nota. Uma despesa pessoal que não foi incluída no evento não mostra a foto para a família. Só dono ou admin vê **Encerrar** e **Cancelar**; a edição encerrada recusa nota e aporte novas. As duas contas veem os mesmos previsto, arrecadado e gasto, sem uma segunda conta de quem deve. | ⏳ |
| AV-125 | Em **Lembretes**, ligue **Prazos** com a antecedência salva. Crie um evento com etapa cujo prazo é hoje. Confira a notificação, o centro e o toque. Desligue **Prazos** e repita. Depois, com **Prazos** ligado, revogue a permissão e reabra o app. Defina um teto abaixo da nota, ligue a nota e, em seguida, ligue outra nota no mesmo teto. | O lembrete sai no canal Prazos. O toque na notificação abre o app. O centro mostra o aviso; o toque no centro marca como lida e não abre rota nova. Com **Prazos** desligado ou sem permissão, o sistema não mostra; o centro ainda mostra. O teto gera um aviso só; a segunda nota não cria outro. | ⏳ |

AV-103 passou no emulador API 37, em build de debug deste branch. Home → **Eventos** mostrou
"Você ainda não tem um evento.". Nome vazio mostrou "Informe o nome do evento.". Fim antes do
começo mostrou "O fim do evento não pode ser antes do começo.". "Viagem" abriu o detalhe com
Planejando e os três valores em R$ 0,00. Encerrar deixou Encerrado e o aviso de nota nova.
"Aluguel" mensal cancelado manteve o nome e mostrou Cancelado. Com o modo avião, "Offline"
gravou. Fechar e abrir o app manteve os eventos. Depois de **Sair e manter os dados**, o
visitante abriu **Eventos** sem pedir conta, criou "Visitante" e o detalhe mostrou os três
zeros. Reabrir o app manteve a lista no modo visitante. Não foi repetido no APK de release.

Neste branch, o detalhe de "Etapas" mostrou "Você ainda não tem uma etapa." e soma R$ 0,00.
Nome vazio mostrou "Informe o nome da etapa.". "Buffet" com R$ 50,00 e prazo 22/12/2026
apareceu como Planejada; previsto e soma ficaram R$ 50,00. Editar mudou a situação para Paga.
Remover tirou a etapa e devolveu a soma a R$ 0,00. Encerrar escondeu **Adicionar etapa** e
**Remover**. Ligar a nota continua em M9.8, então a troca da soma pelo valor da nota ficou nos
testes. Não foi repetido no APK de release.

Neste branch do vínculo, o emulador API 37, em debug, criou o evento "Vinculo" com a etapa
"Buffet". Na revisão, **Incluir neste evento** listou só Offline, Vinculo e Visitante;
Aluguel (cancelado), Etapas e Viagem (encerrados) ficaram de fora. A nota "Padaria" de
R$ 12,50 entrou em Vinculo / Buffet. O detalhe do evento passou a Gasto R$ 12,50 e Nota
R$ 12,50, com a diferença para o previsto. O detalhe da despesa mostrou "Evento: Vinculo" e
"Etapa: Buffet". "Cafe" de R$ 8,00 salvou sem evento e o detalhe mostrou "Esta nota não está
em nenhum evento.". Ligar Cafe a Vinculo / Buffet e depois **Desligar do evento** manteve a
despesa; o total do mês ficou R$ 127,74 antes e depois de ligar e de desligar. Apagar o
evento e sair da família continuam só no teste do repositório. Não foi repetido no APK de
release.

Neste branch do teto, o emulador API 37, em debug, criou o evento "TetoMeta". O detalhe mostrou
"Sem teto." e "Sem meta.". **Definir limites** gravou teto R$ 100,00 e meta R$ 50,00 juntos.
**Adicionar teto de categoria** gravou Alimentação R$ 30,00. Limpar o teto e salvar mostrou
"Sem teto." e o evento continuou. Teto `0,00` apareceu como "Teto: R$ 0,00", não como sem
teto. Sem teto, a revisão de "NotaSemTeto" de R$ 12,50 ligada ao evento não mostrou aviso. Com
o teto em R$ 0,00, a revisão de "NotaComTeto" de R$ 8,00 avisou "O teto do evento foi
ultrapassado em R$ 20,50." e **Confirmar e salvar** gravou a despesa. O total do mês foi de
R$ 140,24 para R$ 148,24. O detalhe repetiu o mesmo aviso. Uma nota de Alimentação de R$ 40,00
mostrou também "O teto de Alimentação foi ultrapassado em R$ 10,00."; essa nota não foi
salva. **Registrar aporte** de R$ 20,00 sem foto e outro de R$ 20,00 com foto da galeria
subiram o arrecadado para R$ 40,00; a meta continuou R$ 50,00. O total do mês ficou
R$ 148,24 e a lista de despesas não mostrou aporte. Encerrar escondeu definir limite, teto de
categoria e registrar aporte. Não foi repetido no APK de release.

Neste branch da recorrência, o emulador API 37, em debug, criou o evento mensal "Aluguel"
com a etapa "Aluguel" de R$ 90,00 e prazo 23/12/2026. A nota "Imobiliaria" de R$ 90,00
entrou nessa etapa. **Encerrar** congelou previsto R$ 90,00, arrecadado R$ 0,00 e gasto
R$ 90,00 e mostrou **Abrir a próxima edição**. A próxima edição ficou Planejando, com
intervalo 23/01/2027 – 23/01/2027, a etapa com prazo 23/01/2027 e sem a nota; arrecadado e
gasto voltaram a R$ 0,00. A lista passou a mostrar esse intervalo. A edição encerrada
permaneceu com gasto R$ 90,00 e com o vínculo. "Viagem", série única encerrada, não mostrou
o botão. Não foi repetido no APK de release.

Neste branch dos lembretes, o emulador API 37, em debug, criou o evento "Lembrete" com a
etapa "Buffet" de R$ 50,00 e prazo 23/12/2026. Com **Prazos** ligado e antecedência **3
dias**, a notificação de sistema saiu no canal `oncheck_deadlines`, com o título "Lembrete
de prazo" e o texto "A etapa Buffet de Lembrete vence em 23/12/2026."
(`capturas/feat-eventos-lembretes/16-notificacao-sistema.png`). O toque abriu o app no
detalhe do evento (`17-toque-abre-app.png`). O centro mostrou a mesma linha; o toque tirou
a bolinha e não abriu rota nova (`19-centro.png` e `20-toque-centro.png`). Com **Prazos**
desligado, a notificação de sistema sumiu e a etapa "Bebida", também com prazo de hoje,
não publicou no sistema; o centro manteve a linha de "Buffet"
(`22-prazos-off.png` e `24-centro-prazos-off.png`). Com **Prazos** ligado de novo e a
permissão revogada, reabrir o app gravou no centro "A etapa Bebida de Lembrete vence em
23/12/2026." e o sistema não mostrou notificação do OnCheck
(`34-centro-sem-permissao.png`). **Definir limites** gravou teto R$ 10,00. A nota "TetoUm"
de R$ 15,00 avisou "O teto do evento foi ultrapassado em R$ 5,00." e o centro recebeu
"Teto ultrapassado" uma vez (`48-centro-teto-um.png`). A nota "TetoDois" de R$ 8,00 avisou
o estouro de R$ 13,00 na revisão e o centro continuou com uma linha só
(`52-centro-teto-unico.png`); o toque nessa linha tirou a bolinha e não abriu rota nova
(`53-toque-teto-centro.png`). **Prazos**, **3 dias** e a permissão voltaram ao estado
inicial. Não foi repetido no APK de release.

Neste branch do limite mensal, o emulador API 37, em debug, abriu a Home sem limite
(`capturas/feat-eventos-orcamento-mensal/01-home-inicial.png`) e a revisão de "NotaSemLimite"
de R$ 12,50 não mostrou aviso mensal (`02-revisao-sem-limite.png`). **Definir limite** gravou
Alimentação R$ 30,00; o gasto já era R$ 62,80 e a Home avisou "O limite mensal de Alimentação
foi ultrapassado em R$ 32,80." (`04-home-limite-alimentacao.png`). A revisão de "NotaLimite"
de R$ 12,50 em Alimentação avisou o estouro de R$ 45,30 e **Confirmar e salvar** gravou a
despesa (`05-revisao-aviso.png` e `06-home-apos-salvar.png`). Ligar a mesma nota a Vinculo
manteve o gasto em R$ 75,30 de R$ 30,00 (`08-nota-ligada.png` e `09-home-apos-evento.png`).
**Registrar aporte** de R$ 20,00 subiu o arrecadado para R$ 20,00; o gasto do limite e o
total do mês não mudaram por causa do aporte (`10-aporte.png` e `11-home-apos-aporte.png`).
Trocar o limite para R$ 50,00 mostrou "R$ 75,30 de R$ 50,00" e o aviso de R$ 25,30
(`13-home-limite-50.png`). **Remover** tirou o limite, manteve Alimentação e a revisão de
"NotaSemAviso" não mostrou aviso (`15-home-sem-limite.png` e `16-revisao-sem-aviso.png`).
O total do mês passou de R$ 261,24 para R$ 273,74 com a nota nova
(`17-home-final.png`). Não foi repetido no APK de release.

Neste branch do evento da família, o emulador API 37, em debug, com as duas contas Google do
aparelho: a aba **Família** listou só Churrasco e EventoJan
(`capturas/feat-eventos-familia/10-familia-eventos.png`). EventoJan ganhou a etapa Aluguel
"um paga por todos" de R$ 5,00, a etapa CarneJan "cada um registra a sua" de R$ 20,00 e a
etapa MercadoPtr apontando para Mercado de R$ 1.010,01, com previsto R$ 0,01
(`07-etapa-cada-um.png` e `08-etapa-aponta-mercado.png`). O detalhe mostrou previsto
R$ 100.020,01, arrecadado R$ 0,00 e gasto R$ 1.066,41 depois de incluir "MERCADO CENTRAL"
de R$ 31,40 com foto (`13-despesa-incluida.png` e `14-foto-incluida-sync.png`). A outra
"MERCADO CENTRAL", também com foto, ficou fora do evento (`17-nota-nao-incluida.png`).
**Encerrar** congelou os três números e mostrou "Este evento não aceita nota nova."
(`16-evento-encerrado.png`); o seletor da nota solta deixou de listar EventoJan
(`18-picker-sem-evento-encerrado.png`). Sem conta, a aba Família pediu para entrar
(`19-visitante-familia.png`). A segunda conta viu EventoJan encerrado, a mesma foto em
**Despesas incluídas** e os mesmos três números (`21-membro-evento-encerrado.png`). No
Churrasco ainda aberto, o membro não viu **Encerrar** nem **Cancelar**
(`23-membro-churrasco-sem-encerrar.png`).

A etapa Casa do Churrasco apontava para Padaria de R$ 0,10 e o gasto era R$ 0,10
(`30-churrasco-antes-valor.png` e `31-churrasco-totais-antes.png`). O detalhe da despesa
compartilhada não oferece troca de valor; o valor de Padaria foi alterado no Room para
R$ 25,00. A etapa passou a mostrar R$ 25,00 e o gasto do Churrasco foi a R$ 25,00, com o
previsto inalterado em R$ 1,70 (`33-familia-padaria-25.png`, `34-churrasco-totais-depois.png`
e `35-churrasco-etapa-depois.png`).

O membro ligou a outra "MERCADO CENTRAL" ao Churrasco; o detalhe listou a nota com foto e o
gasto foi a R$ 56,40 (`44-nota-ligada-churrasco.png` e `48-churrasco-nota-incluida.png`).
**Sair da família** tirou a família da lista do membro (`51-depois-sair.png`). A nota
continuou no histórico, com foto, e deixou de estar em evento (`52-historico-apos-sair.png` e
`53-nota-apos-sair.png`). A conta do dono ainda viu o Churrasco, sem a nota incluída e com
gasto R$ 25,00 (`64-dono-familia.png` e `66-dono-churrasco-apos-saida.png`). No remoto, o
membro ficou `LEFT`, os vínculos ganharam `deleted_at` e o bucket `event-receipts` ficou
vazio. As notas deste aparelho estavam sem `ownerId`; a saída também desfez o vínculo de
EventoJan.

O dono criou EventoCancel, gravou a etapa HistoricoCancel e tocou em **Cancelar**. O detalhe
mostrou Cancelado, a etapa permaneceu e apareceu "Este evento não aceita nota nova."
(`82-evento-cancelado.png`). O seletor da nota solta listou Churrasco e não listou
EventoCancel (`85-picker-sem-cancelado.png`). O remoto gravou a edição `CANCELADO`. Depois
de novo convite, o membro voltou e viu EventoCancel cancelado com a mesma etapa
(`108-membro-eventos-reentrada.png` e `109-membro-evento-cancelado.png`). Não foi repetido
no APK de release.

## 6. Privacidade e dados

- As despesas confirmadas ficam no banco local do aparelho (Room).
- O OCR roda no aparelho com ML Kit, inclusive quando a IA falha. O texto reconhecido pode ser
  enviado ao Gemini junto com a imagem do recibo para a extração; se a IA não responder, os
  campos são preenchidos só com a leitura local e um aviso pede conferência.
- A chamada ao Gemini passa pelo Firebase AI Logic. A imagem ou o texto do recibo sai do
  aparelho e é processado pelo Google.
- Quando você confirma o envio das despesas deste aparelho, ou toca em **Sincronizar agora**, o e-mail da conta, as categorias e as
  despesas (sem os itens da nota e sem a foto) ficam no Supabase. O RLS isola os dados de cada
  conta. O comprovante da família, quando anexado, sobe para um bucket privado do Supabase Storage. O banco guarda só o caminho do arquivo. A leitura usa URL assinada de curta duração.
- Se você cria um link da nota, o instantâneo (estabelecimento, valor, data, categoria, observações, itens e local) e, se houver, a foto ficam no Supabase por 7 dias ou até você revogar. Quem tiver o link vê esses dados sem entrar na conta.
- A localização só é usada quando você pede "usar localização atual" e concede a permissão.
- Para transformar a localização em endereço e para buscar um endereço digitado, o app envia as coordenadas ou o texto da busca ao serviço de geocodificação do sistema, que no Android é do Google.
- O app não vende dados nem usa anúncios. A [política de privacidade](privacidade.md) descreve o
  responsável pelo tratamento, os dados enviados e os canais de exclusão.

Não insira dados de terceiros sem autorização. Para testar, use os recibos fictícios e as
contas de demonstração.

## 7. Como reportar um problema

1. Confira se o problema já está nas limitações conhecidas da release.
2. Abra uma issue em [github.com/914joseph/OnCheck/issues](https://github.com/914joseph/OnCheck/issues)
   usando o template **Feedback da avaliação**.
3. Inclua:
   - ID do caso de teste (`AV-12`, por exemplo);
   - versão do app (em Configurações > Sobre ou nas notas da release);
   - modelo do aparelho e versão do Android;
   - passos para reproduzir;
   - o que aconteceu e o que era esperado;
   - captura de tela ou vídeo, sem dados pessoais.
4. Para uma falha de segurança, não abra issue pública. Use o canal privado descrito em
   [`SECURITY.md`](../SECURITY.md).

Se a IA falhar, informe também se o aparelho tem Google Play Services, se está com root ou
custom ROM e se o erro apareceu com internet ou offline.

## 8. Checklist rápido

- [ ] Baixei o APK da release mais recente e conferi o checksum.
- [ ] Instalei em um celular Android real com Google Play Services.
- [ ] Testei o primeiro uso como visitante.
- [ ] Cadastrei, editei, excluí e desfiz uma despesa.
- [ ] Abri a Lixeira, conferi a data e o prazo, cancelei uma exclusão permanente e confirmei outra.
- [ ] Adicionei, editei e removi itens de uma despesa, inclusive com quantidade fracionária.
- [ ] Abri no detalhe os itens de uma despesa.
- [ ] Preenchi o local de uma despesa pela localização atual e pela busca de endereço, e abri o local no app de mapas.
- [ ] Escaneei um recibo fictício pela câmera e pela galeria.
- [ ] Conferi a revisão, a foto e o texto reconhecido.
- [ ] Testei uma categoria personalizada e a exclusão com realocação.
- [ ] Busquei no Histórico por estabelecimento, observação e local, combinei categoria e período, alternei a ordenação e limpei os filtros pelos chips.
- [ ] Exportei a lista filtrada do Histórico em CSV e abri o arquivo.
- [ ] Testei o app sem internet.
- [ ] Testei criar conta, entrar, sincronizar e sair, quando a release tiver conta.
- [ ] No Perfil logado, conferi nome, e-mail e foto (ou os textos de ausência) e editei o nome e a foto.
- [ ] Entrei com Google e conferi que nome e foto vazios passam a ser os da conta, e que o que eu já tinha editado permanece.
- [ ] Reportei cada problema com o ID do caso de teste e a versão.
