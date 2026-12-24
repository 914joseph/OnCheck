<!-- Preencha tudo. Quem revisa confia no que está escrito aqui. Apague os comentários. -->

<!-- Um "Closes #n" para cada issue do branch. -->
Closes #

- **Branch da spec:** ``
- **Spec:** `docs/specs/`
- **Issues:** # <!-- todas as issues do branch -->

## O que mudou

<!-- De 3 a 6 linhas, para quem não viu a issue. -->

## Por quê

<!-- O motivo da mudança, ligado ao objetivo do branch. -->

## Como foi verificado

<!-- Cole cada comando que você executou e a última linha da saída. "Deveria funcionar" não conta. -->

```text
$ ./gradlew :app:testDebugUnitTest
```

```text
$ ./gradlew :app:assembleDebug
```

## Para conferir no aparelho

<!-- Caminho de tela e resultado esperado. Escreva "não se aplica" se não houver tela.
     Se houver capturas, cite cada uma pelo caminho em capturas/<branch>/ e diga o que ela mostra.
     Não anexe imagem. -->

## Decisões tomadas por conta própria

<!-- Onde a spec era ambígua ou contradizia o código: o que você escolheu e por quê.
     Escreva "nenhuma" se não houver. -->

## Pendências

<!-- O que ficou de fora e por quê. Escreva "nenhuma" se não houver. -->

## Checklist

- [ ] Compila, os testes passam e o lint não tem erro novo
- [ ] Toda lógica nova tem teste que falha se ela quebrar
- [ ] O diff contém só o que as issues pedem
- [ ] Textos novos estão em `strings.xml`; nenhuma regra de negócio dentro de composable
- [ ] Mudança em entidade Room veio com versão, migration, schema e teste
- [ ] Sem segredo, `local.properties`, `.idea/`, binário ou `TODO` novo
- [ ] Impacto na avaliação e caso em `docs/AVALIACAO.md` descritos, ou "não se aplica"
- [ ] `AGENTS.md`, spec e README atualizados quando necessário
