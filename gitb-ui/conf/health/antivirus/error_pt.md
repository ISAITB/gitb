O serviço de verificação antivírus está ativado, mas não está a funcionar corretamente. A verificação do serviço comunicou o seguinte erro:
```
%s
```

#### Qual é o impacto?

Um serviço antivírus ativado mas não funcional fará com que quaisquer envios de ficheiros pelos utilizadores **falhem**. Estes envios incluem:
* **Conjuntos de testes** carregados pelos administradores da comunidade.
* **Propriedades de configuração** de todos os níveis (domínio, organização, sistema, declaração) que sejam do tipo `binary`.
* **Envios de administradores**, tais como recursos da comunidade e do sistema, distintivos e ficheiros de dados.
* **Entradas das sessões de teste** para passos `interact` que sejam envios de ficheiros.

As ações que não envolvem envios de ficheiros continuarão a funcionar. Note também que a execução de sessões de teste que não solicitam envios de ficheiros aos utilizadores continuará a funcionar.

#### Como resolver?

O serviço antivírus está ativado porque a variável de ambiente `ANTIVIRUS_SERVER_ENABLED` está definida como `true`.
Uma solução rápida consiste em defini-la como `false`, para desativar temporariamente as verificações antivírus.

Para resolver o problema de forma completa, deve, no entanto, investigar por que razão o serviço configurado está indisponível ou não está acessível pelo componente `gitb-ui`. A configuração atual (definida através de variáveis de ambiente) é a seguinte:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Certifique-se de que o seu serviço antivírus está em execução e acessível pelo `gitb-ui`, com base nas variáveis de ambiente indicadas. Pode também consultar a [secção sobre antivírus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
do [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
