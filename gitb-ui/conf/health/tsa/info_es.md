El servicio de sellado de tiempo de confianza está actualmente **desactivado**. No supone ningún problema, ya que los sellos de tiempo de confianza son totalmente opcionales.

Al activar el servicio, se incluirán sellos de tiempo de confianza en todos los informes PDF generados, entre ellos:
* Informes y certificados de conformidad.
* Informes de casos de prueba y de pasos de prueba.

Al funcionar en **modo de producción**, incluir sellos de tiempo de confianza como parte de sus firmas (opcionales) sería una buena práctica. Tenga en cuenta que los sellos de tiempo, así como las firmas digitales en general, son totalmente opcionales, y omitirlos no afecta en modo alguno al funcionamiento de la Test Bed.

#### ¿Cómo activar el servicio?

El servicio de sellado de tiempo de confianza se gestiona mediante variables de entorno. Para activarlo, debe adaptar la configuración del componente `gitb-ui` de la siguiente manera (suponiendo el uso de Docker Compose):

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
