O serviço de carimbo temporal de confiança está ativado, mas não está a funcionar corretamente. A verificação do serviço comunicou o seguinte erro:
```
%1$s
```

#### Qual é o impacto?

Um serviço de carimbo temporal de confiança ativado mas não funcional significa que os relatórios PDF configurados para incluir assinaturas digitais serão gerados **sem carimbo temporal de confiança** nas respetivas assinaturas. Significa também que os dados de validação de longo prazo (se `SIGNATURE_LT_ENABLED` estiver definido) não podem ser adicionados a estas assinaturas. Isto afeta:

* Relatórios e certificados de conformidade.
* Relatórios de casos de teste e de passos de teste.

Enquanto este problema persistir, não haverá impacto na execução de testes, noutras ações administrativas nem na geração de relatórios PDF. Cada pedido de carimbo temporal falhado é registado como aviso pelo componente `gitb-ui`.

#### Como resolver?

O serviço de carimbo temporal de confiança está ativado porque a variável de ambiente `TSA_SERVER_ENABLED` está definida como `true`.
Uma solução rápida consiste em defini-la como `false`, para desativar temporariamente os pedidos de carimbo temporal (os relatórios serão então também assinados sem carimbos temporais).

Para resolver o problema de forma completa, deve, no entanto, investigar por que razão o serviço configurado não está acessível pelo componente `gitb-ui` ou não aceita os pedidos. O serviço está atualmente configurado da seguinte forma (todas as definições são variáveis de ambiente do componente `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Verifique se este endereço está correto e se é acessível pelo `gitb-ui` (tendo em conta qualquer proxy configurado).
* `TSA_SERVER_TIMEOUT`: %3$s segundos. Este é o tempo máximo de espera pelo serviço (para ligar e para responder). Aumente-o se o serviço responder lentamente.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Se o serviço exigir autenticação, defina este valor como `true` e indique as credenciais (autenticação HTTP basic) em `TSA_SERVER_USERNAME` e `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Se o serviço exigir uma política de carimbo temporal específica, indique aqui o respetivo identificador de objeto (por exemplo, `1.2.3.4`). Caso contrário, deixe o campo vazio.

Para mais informações de configuração, pode também consultar a [secção sobre carimbos temporais](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
do [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
