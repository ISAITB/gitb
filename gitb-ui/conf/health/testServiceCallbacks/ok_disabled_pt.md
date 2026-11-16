As chamadas de retorno dos [serviços de teste personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) estão **desativadas**. Estas chamadas de retorno seriam efetuadas durante as sessões de teste para:

- Notificar o motor de testes para concluir os passos `receive` pendentes (ou os passos `interact` com manipulador).
- Enviar mensagens a acrescentar ao **registo da sessão de teste**.

#### Como gerir as definições de chamadas de retorno?

Para consultar e gerir as definições de chamadas de retorno dos serviços de teste, aceda ao [ecrã de administração do sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Em alternativa, pode também gerir as chamadas de retorno através de variáveis de ambiente, configuradas no componente `gitb-ui` da seguinte forma:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
  ...
```

Mais informações sobre as variáveis de ambiente disponíveis estão no [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

