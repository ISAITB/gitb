As chamadas de retorno do motor de testes parecem estar a **funcionar corretamente**. Isto significa que os componentes de teste externos e os sistemas em teste devem conseguir chamar o motor de testes `gitb-srv`.

As chamadas de retorno para o motor de testes são utilizados em dois casos:
* Quando os casos de teste **recebem mensagens** dos sistemas em teste.
* Quando são utilizados [serviços de extensão personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) que fornecem dados para os **registos das sessões de teste**.

Os pontos finais do motor de testes responsáveis por isto estão à escuta sob um `CALLBACK_ROOT_URL`, definido como variável do componente `gitb-srv` (assumindo a utilização do Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # O URL raiz de todos os pontos finais de callback para o motor de testes.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

O `CALLBACK_ROOT_URL` atualmente configurado é `%s`.

Se estiver à espera de chamadas ao motor de testes, conforme descrito, certifique-se de que este URL está corretamente configurado. Note que a necessidade de o motor de testes ser acessível publicamente ou apenas localmente depende dos seus casos de teste e da forma como o motor de testes é acedido por quaisquer serviços de teste de apoio. Para mais informações, consulte a [secção sobre o URL de acesso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
do [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
