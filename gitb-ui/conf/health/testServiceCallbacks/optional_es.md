Las [devoluciones de llamada de los servicios de prueba personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) están **activadas**, con las **claves de API** configuradas como **opcionales**. Estas devoluciones de llamada se realizan durante las sesiones de prueba para:

- Notificar al motor de pruebas que complete los pasos `receive` pendientes (o los pasos `interact` con manejador).
- Enviar mensajes que se añadirán al **registro de la sesión de prueba**.

La configuración actual significa que:

- Las devoluciones de llamada REST están %s.
- Las devoluciones de llamada SOAP están %s.
- Los servicios de prueba pueden incluir la cabecera HTTP `ITB-API-KEY` con su clave de API para realizar devoluciones de llamada. Si se proporciona, la clave de API se verifica y la devolución de llamada se rechaza si no es válida. Si no se proporciona ninguna clave de API, la devolución de llamada se acepta igualmente.

Se trata de una **fase transitoria** destinada a permitir que los servicios de prueba existentes se actualicen gradualmente para proporcionar su clave de API.

#### ¿Cuál es el impacto?

Mientras las claves de API sean opcionales, un servicio externo podría enviar una notificación para cualquier sesión de prueba activa siempre que conozca su identificador. Por este motivo, esta configuración debe considerarse temporal.

Las devoluciones de llamada aceptadas sin clave de API se notifican como advertencias en el **registro del motor de pruebas** (una vez por sesión de prueba y remitente), lo que permite identificar los servicios que todavía deben actualizarse. No se incluyen en los registros de las sesiones de prueba.

#### ¿Cómo completar la transición?

Cuando todos los servicios de prueba proporcionen su clave de API, desactive la opción **Las claves de API son opcionales** para que se requieran claves de API en todas las devoluciones de llamada. Puede consultar y gestionar la configuración de las devoluciones de llamada de los servicios de prueba en la [pantalla de administración del sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativamente, también puede gestionar las devoluciones de llamada mediante variables de entorno definidas en el componente `gitb-ui`, de la siguiente manera:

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
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Puede encontrar más información sobre las variables de entorno disponibles en la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
