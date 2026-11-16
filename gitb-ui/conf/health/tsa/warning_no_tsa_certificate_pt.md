O serviço de carimbo temporal de confiança está **ativado** e **a funcionar**, mas os carimbos temporais que fornece **não incluem o certificado do serviço**. Ao mesmo tempo, a Test Bed está configurada para incluir dados de validação de longo prazo nas assinaturas PDF (a variável de ambiente `SIGNATURE_LT_ENABLED` está definida como `true`).

#### Qual é o impacto?

Os dados de validação de longo prazo (certificados e informação de revogação, que resultam em assinaturas do nível **B-LT** da PAdES baseline) são também recolhidos para o certificado do serviço que emitiu o carimbo temporal de confiança. Como o serviço não fornece o seu certificado, **não podem ser adicionados dados de validação para o carimbo temporal**. Os relatórios PDF configurados para incluir assinaturas digitais continuarão a ser gerados e assinados, com um carimbo temporal de confiança e com os dados de validação do certificado de assinatura. No entanto, os validadores que não consigam obter de outra forma o certificado do serviço de carimbo temporal poderão não conseguir verificar o carimbo temporal. As assinaturas digitais são opcionais, pelo que isto não afeta de forma alguma o funcionamento da Test Bed.

#### Como resolver?

Os pedidos de carimbo temporal pedem sempre ao serviço que inclua o seu certificado, pelo que se trata de uma escolha do serviço que está a utilizar. Deve utilizar um serviço que inclua o seu certificado nos carimbos temporais que emite ou, se não forem necessários dados de validação de longo prazo, definir `SIGNATURE_LT_ENABLED` como `false`. O serviço está atualmente configurado da seguinte forma (todas as definições são variáveis de ambiente do componente `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s segundos
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Para mais informações de configuração, pode também consultar a [secção sobre carimbos temporais](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
do [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
