Las devoluciones de llamada de los [servicios de prueba personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) están **activadas**, pero no se exige que se faciliten **claves de API** válidas. Estas devoluciones de llamada se realizan durante las sesiones de prueba para:

- Notificar al motor de pruebas que complete los pasos `receive` pendientes (o los pasos `interact` con manejador).
- Enviar mensajes que se añadirán al **registro de la sesión de prueba**.

La configuración actual implica que:

- Las devoluciones de llamada REST están %s.
- Las devoluciones de llamada SOAP están %s.
- No se exige a los servicios de prueba que faciliten una clave de API válida para realizar devoluciones de llamada.

Tener las claves de API desactivadas es una configuración esperada, dado que actualmente se ejecuta en **modo de desarrollo**. En una instancia de producción se recomienda encarecidamente, aunque no es obligatorio, desactivar las API de devolución de llamada que no se utilicen y exigir claves de API si se esperan devoluciones de llamada.

#### ¿Cómo gestionar la configuración de las devoluciones de llamada?

Para consultar y gestionar la configuración de las devoluciones de llamada de los servicios de prueba, acceda a la [pantalla de administración del sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Como alternativa, también puede gestionar las devoluciones de llamada mediante variables de entorno definidas en el componente `gitb-ui` de la siguiente manera:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
  ...
```

Encontrará más información sobre las variables de entorno disponibles en la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
