El servicio de sellado de tiempo de confianza está **activado** y **funciona**, pero los sellos de tiempo que proporciona **no incluyen el certificado del servicio**. Además, Test Bed está configurada para incluir datos de validación a largo plazo en las firmas PDF (la variable de entorno `SIGNATURE_LT_ENABLED` tiene el valor `true`).

#### ¿Cuál es el impacto?

Los datos de validación a largo plazo (certificados e información de revocación, que dan lugar a firmas del nivel **B-LT** de PAdES baseline) también se recopilan para el certificado del servicio que emitió el sello de tiempo de confianza. Como el servicio no proporciona su certificado, **no se pueden añadir datos de validación para el sello de tiempo**. Los informes PDF configurados para incluir firmas digitales seguirán generándose y firmándose, con sello de tiempo de confianza y con los datos de validación del certificado de firma. Sin embargo, los validadores que no puedan obtener de otra forma el certificado del servicio de sellado de tiempo podrían no ser capaces de verificar el sello. Las firmas digitales son opcionales, por lo que esto no afecta en modo alguno al funcionamiento de la Test Bed.

#### ¿Cómo solucionarlo?

Las solicitudes de sellado de tiempo siempre piden al servicio que incluya su certificado, por lo que se trata de una decisión del servicio que utiliza. Puede utilizar un servicio que incluya su certificado en los sellos de tiempo que emite o, si no necesita datos de validación a largo plazo, establecer `SIGNATURE_LT_ENABLED` en `false`. El servicio está configurado actualmente de la siguiente manera (todos los ajustes son variables de entorno del componente `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s segundos
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Para más información sobre la configuración, también puede consultar la [sección sobre sellos de tiempo](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) de la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
