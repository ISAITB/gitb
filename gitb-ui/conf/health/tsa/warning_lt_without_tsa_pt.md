O serviço de carimbo temporal de confiança está atualmente **desativado**, mas a Test Bed está configurada para incluir dados de validação de longo prazo nas assinaturas PDF (a variável de ambiente `SIGNATURE_LT_ENABLED` está definida como `true`).

#### Qual é o impacto?

Os dados de validação de longo prazo (certificados e informação de revogação, que resultam em assinaturas do nível **B-LT** da PAdES baseline) só podem ser adicionados a assinaturas que incluam um carimbo temporal de confiança. Como não está ativado nenhum serviço de carimbo temporal, o nível B-LT configurado **não será alcançado**. Os relatórios PDF configurados para incluir assinaturas digitais continuarão a ser gerados e assinados, mas apenas com o nível básico **B-B** e sem dados de validação. As assinaturas digitais são opcionais, pelo que isto não afeta de forma alguma o funcionamento da Test Bed.

#### Como resolver?

Deve ativar o serviço de carimbo temporal de confiança ou, se não forem necessários dados de validação de longo prazo, definir `SIGNATURE_LT_ENABLED` como `false`. O serviço de carimbo temporal de confiança é gerido através de variáveis de ambiente. Para o ativar, adapte a configuração do componente `gitb-ui` da seguinte forma (assumindo a utilização do Docker Compose):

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
