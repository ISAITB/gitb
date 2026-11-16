El servicio de análisis antivirus está activado, pero no funciona correctamente. La comprobación del servicio ha notificado el siguiente error:
```
%s
```

#### ¿Cuál es el impacto?

Un servicio antivirus activado pero que no funciona hará que cualquier carga de archivos realizada por los usuarios **falle**. Entre estas cargas se incluyen:
* **Conjuntos de pruebas** cargados por los administradores de la comunidad.
* **Propiedades de configuración** de todos los niveles (dominio, organización, sistema, declaración) que sean de tipo `binary`.
* **Cargas de los administradores**, como recursos de la comunidad y del sistema, insignias y archivos de datos.
* **Entradas de las sesiones de prueba** para los pasos `interact` que son cargas de archivos.

Las acciones que no implican cargas de archivos seguirán funcionando. Tenga en cuenta también que la ejecución de sesiones de prueba que no requieren cargas de usuarios seguirá funcionando.

#### ¿Cómo solucionarlo?

El servicio antivirus está activado porque la variable de entorno `ANTIVIRUS_SERVER_ENABLED` tiene el valor `true`. Una solución rápida consiste en establecer este valor en `false` para desactivar temporalmente los análisis antivirus.

Para solucionarlo por completo, debe investigar por qué el servicio configurado no está disponible o no es accesible para el componente `gitb-ui`. La configuración actual (definida mediante variables de entorno) es la siguiente:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Asegúrese de que su servicio antivirus está en funcionamiento y de que es accesible para `gitb-ui` según las variables de entorno indicadas. También puede consultar la [sección sobre antivirus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning) de la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
