Las comunicaciones de la interfaz de usuario **se están retrasando**. Esto significa que el componente `gitb-ui` puede abrir una conexión de eventos enviados por el servidor con su interfaz (que se ejecuta en el navegador del usuario), pero los eventos que envía no llegan de inmediato.

#### ¿Cuál es el impacto?

Las actualizaciones de las sesiones de prueba en curso (por ejemplo, el progreso de los pasos de prueba o las solicitudes de entrada del usuario) llegarán a la interfaz de usuario con retraso o a ráfagas. Cuando las pruebas se ejecutan de forma interactiva a través de la interfaz de usuario, pueden parecer bloqueadas o avanzar con largos retrasos. Tenga en cuenta que sigue siendo posible ejecutar pruebas sin depender de esta comunicación:
* A través de la interfaz de usuario, seleccionando iniciar las pruebas en **segundo plano**.
* A través de la **API REST** (si está activada).

#### ¿Cómo solucionarlo?

Normalmente se debe a un **proxy inverso** (u otro componente de red) situado entre los usuarios y el componente `gitb-ui` que almacena en búfer las respuestas. Debe desactivar el almacenamiento en búfer de las respuestas para las rutas de la Test Bed, por ejemplo:
* Para **nginx**, establezca `proxy_buffering off;` (la Test Bed también envía una cabecera de respuesta `X-Accel-Buffering: no`, que desactiva el búfer en nginx de forma predeterminada, salvo que el proxy esté configurado para ignorarla mediante `proxy_ignore_headers`).
* Para **Apache HTTP Server**, utilice `flushpackets=on` en la definición de `ProxyPass`.
* Para **HAProxy**, no utilice `option http-buffer-request` y asegúrese de que no se aplique compresión a las respuestas `text/event-stream`.
* Para los **controladores de ingreso de Kubernetes**, aplique las anotaciones equivalentes para desactivar el búfer del proxy.

Asegúrese también de que cualquier compresión (por ejemplo, gzip) aplicada por el proxy no esté activada para las respuestas `text/event-stream`.

Para más información, puede consultar la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) y, en concreto, la sección sobre [configuración de un proxy inverso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
