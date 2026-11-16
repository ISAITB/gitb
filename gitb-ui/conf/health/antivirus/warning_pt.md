O serviço de verificação antivírus está atualmente **desativado**. Dado que está a funcionar em **modo de produção**, isto é considerado uma vulnerabilidade importante a resolver.

#### Qual é o impacto?

Um serviço de verificação antivírus desativado não gera erros, mas significa que os envios de ficheiros dos utilizadores não estão atualmente a ser analisados. Estes envios incluem:

* **Conjuntos de testes** carregados pelos administradores da comunidade.
* **Propriedades de configuração** de todos os níveis (domínio, organização, sistema, declaração) que sejam do tipo `binary`.
* **Envios de administradores**, tais como recursos da comunidade e do sistema, distintivos e ficheiros de dados.
* **Entradas das sessões de teste** para passos `interact` que sejam envios de ficheiros.

Considerando que está a funcionar em **modo de produção**, pressupõe-se que os utilizadores finais acedem à sua instância da Test Bed. Dependendo da configuração dos seus testes, poderá estar vulnerável a ficheiros maliciosos carregados por utilizadores que não são administradores e que não sejam detetados.

#### Como ativar o serviço?

O serviço antivírus é gerido através de variáveis de ambiente. Para ativar o serviço, deve adaptar a configuração do componente `gitb-ui` da seguinte forma (assumindo a utilização do Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Definir como true para ativar o serviço.
     - ANTIVIRUS_SERVER_ENABLED = true
     # O endereço do servidor no qual o serviço antivírus pode ser contactado pelo gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # A porta na qual o serviço antivírus está à escuta.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Mais informações estão disponíveis na [secção sobre antivírus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
do [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
