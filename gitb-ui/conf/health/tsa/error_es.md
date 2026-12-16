El servicio de sellado de tiempo de confianza está activado, pero no funciona correctamente. La comprobación del servicio ha notificado el siguiente error:
```
%1$s
```

#### ¿Cuál es el impacto?

Un servicio de sellado de tiempo de confianza activado pero que no funciona hace que los informes PDF configurados para incluir firmas digitales se generen **sin sello de tiempo de confianza** en sus firmas. Además, los datos de validación a largo plazo (si `SIGNATURE_LT_ENABLED` está definido) no podrán añadirse a dichas firmas. Esto afecta a:

* Informes y certificados de conformidad.
* Informes de casos de prueba y de pasos de prueba.

Mientras persista este problema, no habrá impacto en la ejecución de pruebas, en otras acciones administrativas ni en la generación de informes PDF. Cada solicitud de sellado de tiempo fallida se registra como advertencia por el componente `gitb-ui`.

#### ¿Cómo solucionarlo?

El servicio de sellado de tiempo de confianza está activado porque la variable de entorno `TSA_SERVER_ENABLED` tiene el valor `true`. Una solución temporal rápida consiste en establecer este valor en `false` para desactivar temporalmente las solicitudes de sellado de tiempo (los informes se firmarán entonces también sin sello de tiempo).

Para solucionarlo por completo, debe investigar por qué el componente `gitb-ui` no puede acceder al servicio configurado o por qué este no acepta sus solicitudes. El servicio está configurado actualmente de la siguiente manera (todos los ajustes son variables de entorno del componente `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Compruebe que esta dirección es correcta y que `gitb-ui` puede alcanzarla (teniendo en cuenta cualquier proxy configurado).
* `TSA_SERVER_TIMEOUT`: %3$s segundos. Es el tiempo máximo de espera del servicio (para conectar y para responder). Auméntelo si el servicio responde lentamente.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Si el servicio requiere autenticación, establezca este valor en `true` e indique las credenciales (autenticación HTTP básica) en `TSA_SERVER_USERNAME` y `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Si el servicio requiere una política de sellado de tiempo específica, indique aquí su identificador de objeto (por ejemplo, `1.2.3.4`). De lo contrario, déjelo vacío.

Para más información sobre la configuración, también puede consultar la [sección sobre sellos de tiempo](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
de la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
