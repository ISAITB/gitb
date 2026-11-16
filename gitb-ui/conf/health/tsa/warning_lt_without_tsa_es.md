El servicio de sellado de tiempo de confianza está actualmente **desactivado**, pero Test Bed está configurada para incluir datos de validación a largo plazo en las firmas PDF (la variable de entorno `SIGNATURE_LT_ENABLED` tiene el valor `true`).

#### ¿Cuál es el impacto?

Los datos de validación a largo plazo (certificados e información de revocación, que dan lugar a firmas del nivel **B-LT** de PAdES baseline) solo pueden añadirse a firmas que incluyan un sello de tiempo de confianza. Como no hay ningún servicio de sellado de tiempo activado, el nivel B-LT configurado **no se alcanzará**. Los informes PDF configurados para incluir firmas digitales seguirán generándose y firmándose, pero solo con el nivel básico **B-B** y sin datos de validación. Las firmas digitales son opcionales, por lo que esto no afecta en modo alguno al funcionamiento de la Test Bed.

#### ¿Cómo solucionarlo?

Puede activar el servicio de sellado de tiempo de confianza o, si no necesita datos de validación a largo plazo, establecer `SIGNATURE_LT_ENABLED` en `false`. El servicio de sellado de tiempo de confianza se gestiona mediante variables de entorno. Para activarlo, adapte la configuración del componente `gitb-ui` de la siguiente manera (suponiendo el uso de Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Establezca true para activar el servicio.
     - TSA_SERVER_ENABLED = true
     # La dirección del host en la que gitb-ui puede acceder al servicio de sellado de tiempo.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Opcional: el tiempo máximo (en segundos) de espera del servicio de sellado de tiempo (30 por defecto).
     - TSA_SERVER_TIMEOUT = 30
     # Opcional: establezca true si el servicio de sellado de tiempo requiere autenticación (autenticación HTTP básica).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Opcional: el identificador de objeto de la política de sellado de tiempo que se solicita, si el servicio requiere una específica.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Solo `TSA_SERVER_ENABLED` y `TSA_SERVER_URL` son obligatorios. El resto de ajustes son opcionales y solo son necesarios si su servicio de sellado de tiempo los requiere.

Encontrará más información en la [sección sobre sellos de tiempo](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) de la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
