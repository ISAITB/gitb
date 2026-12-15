As [chamadas de retorno dos serviços de teste personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) estão **ativadas**, com as **chaves API** definidas como **opcionais**. Estas chamadas de retorno são efetuadas durante as sessões de teste para:

- Notificar o motor de teste para concluir os passos `receive` pendentes (ou os passos `interact` com handler).
- Enviar mensagens a acrescentar ao **registo da sessão de teste**.

A configuração atual significa que:

- As chamadas de retorno REST estão %s.
- As chamadas de retorno SOAP estão %s.
- Os serviços de teste podem incluir o cabeçalho HTTP `ITB-API-KEY` com a respetiva chave API para efetuar chamadas de retorno. Se for fornecida, a chave API é verificada e a chamada de retorno é rejeitada se for inválida. Se não for fornecida nenhuma chave API, a chamada de retorno continua a ser aceite.

Trata-se de uma **fase transitória**, destinada a permitir que os serviços de teste existentes sejam atualizados gradualmente para fornecerem a respetiva chave API.

#### Qual é o impacto?

Enquanto as chaves API forem opcionais, um serviço externo poderá enviar uma notificação para qualquer sessão de teste ativa, desde que conheça o respetivo identificador. Por este motivo, esta definição deve ser considerada temporária.

As chamadas de retorno aceites sem chave API são comunicadas como avisos no **registo do motor de teste** (uma vez por sessão de teste e por emissor), permitindo identificar os serviços que ainda precisam de ser atualizados. Não são incluídas nos registos das sessões de teste.

#### Como concluir a transição?

Quando todos os serviços de teste fornecerem a respetiva chave API, desative a opção **As chaves API são opcionais** para que as chaves API sejam exigidas em todas as chamadas de retorno. Pode consultar e gerir as definições de chamadas de retorno dos serviços de teste no [ecrã de administração do sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Em alternativa, pode também gerir as chamadas de retorno através de variáveis de ambiente definidas no componente `gitb-ui`, da seguinte forma:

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
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Pode encontrar mais informações sobre as variáveis de ambiente disponíveis no [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
