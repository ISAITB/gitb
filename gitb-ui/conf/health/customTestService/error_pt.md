O serviço %s personalizado com o identificador `%s` **não está a funcionar corretamente**. A verificação do serviço comunicou o seguinte erro:
```
%s
```

#### Qual é o impacto?

Se este serviço de teste for utilizado ativamente nos casos de teste como manipulador dos passos de teste relevantes, esses passos resultarão em falhas. Para determinar onde este serviço é utilizado, procure os passos %s que definem `$DOMAIN{%s}` como atributo `handler`.

#### Como resolver?

Para resolver este problema:
1. Certifique-se de que o serviço está acessível em `%s`.
2. Certifique-se de que a operação `getModuleDefinition()` do serviço está implementada.

Caso este serviço não seja utilizado nos testes ou deva estar indisponível, deve defini-lo como **não monitorizado**. Isto pode ser feito ao [editar as informações do serviço](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Para mais informações sobre a operação `getModuleDefinition()` utilizada na verificação de estado, consulte a
[documentação dos serviços de teste GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
