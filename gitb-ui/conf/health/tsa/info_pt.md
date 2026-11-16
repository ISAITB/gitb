O serviço de carimbo temporal de confiança está atualmente **desativado**. Não se trata de um problema, uma vez que os carimbos temporais de confiança são totalmente opcionais.

A ativação do serviço incluirá carimbos temporais de confiança em todos os relatórios PDF gerados, incluindo:
* Relatórios e certificados de conformidade.
* Relatórios de casos de teste e de passos de teste.

Quando em **modo de produção**, a inclusão de carimbos temporais de confiança nas assinaturas (opcionais) é uma boa prática. Note que os carimbos temporais, e as assinaturas digitais em geral, são totalmente opcionais, e a sua omissão não afeta de forma alguma o funcionamento da Test Bed.

#### Como ativar o serviço?

O serviço de carimbo temporal de confiança é gerido através de variáveis de ambiente. Para ativar o serviço, deve adaptar a configuração do componente `gitb-ui` da seguinte forma (assumindo a utilização do Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Definir como true para ativar o serviço.
     - TSA_SERVER_ENABLED = true
     # O endereço do servidor no qual o serviço de carimbo temporal pode ser contactado pelo gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Opcional: o tempo máximo (em segundos) de espera pelo serviço de carimbo temporal (30 por omissão).
     - TSA_SERVER_TIMEOUT = 30
     # Opcional: definir como true se o serviço de carimbo temporal exigir autenticação (autenticação HTTP basic).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Opcional: o identificador de objeto da política de carimbo temporal a pedir, se o serviço exigir uma específica.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Apenas `TSA_SERVER_ENABLED` e `TSA_SERVER_URL` são obrigatórios. As restantes definições são opcionais e só são necessárias se o seu serviço de carimbo temporal as exigir.

Mais informações estão disponíveis na [secção sobre carimbos temporais](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
do [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
