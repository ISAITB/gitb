As chamadas de retorno do motor de testes **não estão a funcionar corretamente**. A verificação do motor de testes `gitb-srv` comunicou o seguinte erro:
```
%s
```

#### Qual é o impacto?

Enquanto o componente `gitb-srv` estiver em baixo:
* Os utilizadores não poderão **iniciar sessões de teste**.
* Os administradores não poderão **consultar as definições dos casos de teste**.

#### Como resolver?

Para resolver este problema, siga os seguintes passos, por esta ordem:
1. Certifique-se de que o `gitb-srv` está em execução.
2. Verifique a configuração da sua rede interna, para garantir que nada bloqueia o acesso entre o `gitb-ui` e o `gitb-srv`.

Para mais informações, pode consultar o [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
