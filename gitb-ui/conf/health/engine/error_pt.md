As comunicações do motor de testes **não estão a funcionar corretamente**. Isto significa que os componentes `gitb-ui` e `gitb-srv` não conseguem comunicar entre si. Os testes efetuados e os erros comunicados estão listados abaixo.

**Teste 1:** Acesso do `gitb-ui` ao `gitb-srv` - **%s**
```
%s
```

**Teste 2:** Acesso do `gitb-srv` ao `gitb-ui` (atualizações do estado das sessões) - **%s**
```
%s
```

**Teste 3:** Acesso do `gitb-srv` ao `gitb-ui` (consulta de recursos) - **%s**
```
%s
```

#### Qual é o impacto?

Se a comunicação entre o `gitb-ui` e o `gitb-srv` estiver interrompida, isto significa que:
* Os utilizadores não poderão **iniciar sessões de teste**.
* Os administradores não poderão **consultar as definições dos casos de teste**.

#### Como resolver?

Para resolver este problema, siga os seguintes passos, por esta ordem:
1. Certifique-se de que o `gitb-srv` está em execução.
2. Caso tenha definido um [contexto raiz personalizado](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   para o `gitb-ui`, através da variável `WEB_CONTEXT_ROOT`, certifique-se de que o `REPOSITORY_ROOT_URL` do `gitb-srv` está definido em conformidade. Estes estão atualmente definidos, respetivamente, como `%s` e `%s`.
3. Certifique-se de que as variáveis `HMAC_KEY` do `gitb-ui` e do `gitb-srv` são iguais. Estas estão atualmente %s.
4. Verifique a configuração da sua rede interna, para garantir que nada bloqueia o acesso entre o `gitb-ui` e o `gitb-srv`.

Para mais informações, pode consultar o [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
