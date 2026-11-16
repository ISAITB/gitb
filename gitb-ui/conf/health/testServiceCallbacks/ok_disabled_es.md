Las devoluciones de llamada de los [servicios de prueba personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) están **desactivadas**. Estas devoluciones de llamada se realizarían durante las sesiones de prueba para:

- Notificar al motor de pruebas que complete los pasos `receive` pendientes (o los pasos `interact` con manejador).
- Enviar mensajes que se añadirán al **registro de la sesión de prueba**.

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
