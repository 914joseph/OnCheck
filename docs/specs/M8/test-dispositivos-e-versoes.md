# Spec — `test/dispositivos-e-versoes`

| | |
|---|---|
| Fase | M8 · Prioridade P0 · Tamanho M |
| Depende de | `chore/release` (APK assinado), `feat/ia/app-check-producao` |
| Épico | Entrega para avaliadores |
| Issues | M8.20 (#125), M8.21 (#126) |
| Adequado para | Só com a pessoa no loop. A IA e o Play Integrity precisam de celular real; o ZCode cobre emulador, layout e fluxos sem IA. |

## 1. Resultado esperado

Existe evidência, com data, modelo e versão Android, de que o APK de release instala, abre e
executa os fluxos críticos em aparelhos reais; os bloqueantes foram corrigidos e as limitações
conhecidas estão no guia do avaliador.

## 2. Contexto

O `minSdk` é 26 e o `targetSdk` é 36. O emulador instalado é o `Medium_Phone_API_37.0`. O
`AGENTS.md` já registra que testes em API 26/27 são da pessoa. O Play Integrity pode recusar
emuladores, e a IA só é considerada testada em celular real com Google Play Services.

A matriz não precisa cobrir todo aparelho do mercado. Precisa cobrir o mínimo que o avaliador
pode ter, os fluxos de câmera/permissão e as telas que mais quebram: compacta, grande e, se
disponível, tablet. O que não foi testado precisa estar escrito, não presumido.

**Leia antes de começar**

1. `app/build.gradle.kts`: `minSdk`, `targetSdk`, `versionCode`.
2. `docs/AVALIACAO.md`: roteiro por feature e requisitos.
3. `docs/RELEASE.md`: smoke test mínimo.
4. `AGENTS.md`, seção "Verificar no emulador".
5. `app/src/main/AndroidManifest.xml`: permissões e câmera opcional.

**Estado atual:** o emulador API 37 está disponível no computador de desenvolvimento. Aparelhos
físicos, versões Android antigas e tablet dependem da pessoa; registrar quais existem antes de
prometer a matriz.

## 3. Decisões já tomadas

- IA, câmera real, App Check e atualização por cima só contam em aparelho físico.
- Emulador serve para layout, rotação, fonte, tema e fluxos sem IA.
- A matriz mínima é: um aparelho API 26 (Android 8), um API 33+ e o aparelho principal da pessoa;
  acrescentar o que estiver disponível. Não inventar aparelho.
- Resultado por fluxo, não só "passou": registrar o que falhou e a versão.
- Capturas com dados fictícios; dados pessoais ficam fora do repositório.

## 4. Tarefas

### M8.20 — Matriz de aparelhos e versões

- **O que:** testar o APK de release nos aparelhos/versões disponíveis e registrar a matriz.
- **Arquivos:** criar `docs/testes/dispositivos.md`; atualizar `docs/AVALIACAO.md` com as
  limitações encontradas; corrigir bloqueantes no código ou em issue própria.
- **Como:**
  1. Liste os aparelhos disponíveis: modelo, versão Android/API, tamanho de tela, Google Play
     Services, root/custom ROM e se a câmera funciona. Não registre IMEI, número de telefone ou
     e-mail.
  2. Preencha a matriz com os fluxos: instalação, primeiro uso, cadastro manual, scanner pela
     câmera, scanner pela galeria, IA, offline, edição/exclusão, categorias, tema, rotação,
     fonte 200%, permissão negada, atualização por cima e, se entregue, conta/família.
  3. Use `adb logcat -d -s AndroidRuntime:E` e confira se há queda de `com.oncheck.app`.
  4. Para cada falha, registre a gravidade e a issue; bloqueante impede a release.
  5. Se a IA falhar por Play Integrity, registre modelo/versão e trate como limitação do aparelho,
     não como bug genérico.
- **Critérios de aceitação:**
  - [ ] A matriz tem pelo menos um aparelho físico com Google Play Services e a IA funciona nele.
  - [ ] API 26/27 foi testada ou a ausência está registrada como pendência da pessoa.
  - [ ] Câmera, galeria, permissão negada, rotação e fonte 200% têm resultado registrado.
  - [ ] Nenhuma queda de `com.oncheck.app` no logcat dos fluxos testados.
  - [ ] Todo bloqueante tem issue e correção ou a release está bloqueada.
- **Verificação:** `./gradlew :app:assembleRelease`, `adb install -r`, roteiro da matriz,
  `adb logcat`, capturas. A pessoa confere os aparelhos que só ela tem.
- **Não fazer:** marcar como testado o que só rodou no emulador, testar IA com APK de debug ou
  ignorar aparelho sem GMS.
- **Ponto de verificação:** a matriz precisa estar preenchida antes do smoke test final.

### M8.21 — Smoke test de avaliação a partir do APK do rascunho

- **O que:** repetir o caminho real do avaliador, do download à abertura de uma issue, com o APK
  do rascunho da release.
- **Arquivos:** criar `docs/evidencias/avaliacao-<versão>.md`; atualizar `docs/AVALIACAO.md` e
  `docs/RELEASE.md` se o caminho mudar.
- **Como:**
  1. Baixe o APK do rascunho da release, de preferência em uma sessão autenticada; o download
     anônimo só é possível depois da virada pública. Registre a limitação enquanto o repositório
     estiver privado.
  2. Confira o checksum, instale e abra.
  3. Siga o roteiro de `docs/AVALIACAO.md` na ordem, marcando cada caso com data e resultado.
  4. Teste a atualização por cima de uma versão anterior e a desinstalação/limpeza de dados.
  5. Teste uma conta de demonstração e, se houver família, os dois lados.
  6. Abra uma issue de feedback de teste e confirme que o template funciona.
  7. Registre a evidência com versão, checksum, aparelho/API, data e links das capturas.
- **Critérios de aceitação:**
  - [ ] O APK baixado do rascunho da Release instala sem Android Studio e sem clone.
  - [ ] Todos os casos P0 do guia passam ou estão bloqueados com issue.
  - [ ] A atualização por cima preserva os dados locais.
  - [ ] O avaliador consegue reportar pelo template, com versão e aparelho.
  - [ ] A evidência está versionada e não contém dados pessoais.
- **Verificação:** download real, checksum, instalação, roteiro completo, issue de teste e
  arquivo de evidência.
- **Não fazer:** testar só o APK gerado localmente, usar dados reais ou declarar a release pronta
  com caso P0 pendente.
- **Ponto de verificação:** o smoke test precisa passar antes da publicação (M8.16), que pertence
  a `chore/release` e acontece depois do guia (M8.22-M8.24).

## 5. Fora do escopo

- Comprar aparelhos ou contratar serviços de device farm.
- Testar todas as marcas/modelos do mercado.
- Corrigir features de M3–M7; o que faltar vira issue no branch responsável.
- Publicar a release: pertence a `chore/release`.

## 6. Pegadinhas

- Emulador com Play Store pode até instalar o app, mas o Play Integrity frequentemente recusa.
- Um APK de release assinado com outra chave não atualiza por cima; desinstalar apaga dados.
- `targetSdk` 36 muda comportamento de permissões e edge-to-edge; testar em API antiga e nova.
- Fonte 200% e tela pequena quebram layouts que parecem bons no emulador padrão.
- Câmera do emulador não representa câmera real; use galeria para layout e celular para IA.

## 7. Commits sugeridos

```text
test(dispositivos): registrar matriz de aparelhos e versoes     refs #n
test(avaliacao): executar smoke test do rascunho da release       refs #n
```

## 8. Para a pessoa revisar

- Separar os aparelhos disponíveis e informar quais APIs podem ser testadas.
- Testar a IA em pelo menos um celular real com Play Services.
- Conferir a matriz e o arquivo de evidência antes da publicação.
