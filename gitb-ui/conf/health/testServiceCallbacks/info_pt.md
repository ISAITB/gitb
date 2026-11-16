As chamadas de retorno dos [serviços de teste personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) estão **ativadas**, mas sem exigir o fornecimento de **chaves API** válidas. Estas chamadas de retorno são efetuadas durante as sessões de teste para:

- Notificar o motor de testes para concluir os passos `receive` pendentes (ou os passos `interact` com manipulador).
- Enviar mensagens a acrescentar ao **registo da sessão de teste**.

A configuração atual significa que:

- Chamadas de retorno REST: %s.
- Chamadas de retorno SOAP: %s.
- Os serviços de teste não são obrigados a fornecer uma chave API válida para efetuar chamadas de retorno.

A desativação das chaves API é uma definição esperada, dado que está atualmente a funcionar em **modo de desenvolvimento**. Para uma instância de produção, recomenda-se vivamente, embora não seja obrigatório, que desative as APIs de chamada de retorno não utilizadas e que exija chaves API se forem esperados chamadas de retorno.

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

