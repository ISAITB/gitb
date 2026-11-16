Las devoluciones de llamada de los [servicios de prueba personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) están **activadas** y requieren que se presenten **claves de API** válidas. Estas devoluciones de llamada se realizan durante las sesiones de prueba para:

- Notificar al motor de pruebas que complete los pasos `receive` pendientes (o los pasos `interact` con manejador).
- Enviar mensajes que se añadirán al **registro de la sesión de prueba**.

La configuración actual implica que:

- Las devoluciones de llamada REST están %s.
- Las devoluciones de llamada SOAP están %s.
- Los servicios de prueba deben incluir la cabecera HTTP `ITB-API-KEY` con una clave de API válida para realizar devoluciones de llamada.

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
