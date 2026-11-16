Las comunicaciones de la interfaz de usuario **no funcionan correctamente**. Esto significa que el componente `gitb-ui` no puede establecer conexiones de eventos enviados por el servidor con su interfaz (que se ejecuta en el navegador del usuario).

#### ¿Cuál es el impacto?

Cuando no se pueden establecer estas conexiones, las sesiones de prueba no podrán iniciarse al ejecutarse de forma interactiva a través de la interfaz de usuario (las pruebas parecerán bloqueadas y nunca avanzarán). Tenga en cuenta que, aunque las sesiones de prueba no puedan iniciarse de forma interactiva, sigue siendo posible hacerlo:

* A través de la interfaz de usuario, seleccionando iniciar las pruebas en **segundo plano**.
* A través de la **API REST** (si está activada).

#### ¿Cómo solucionarlo?

Los problemas de comunicación se deben normalmente a:
* Variables de entorno mal configuradas en la configuración de la Test Bed en lo que respecta a su exposición de rutas públicas.
* Un **proxy inverso** o un **cortafuegos** mal configurado situado entre los usuarios que acceden a la Test Bed y el componente `gitb-ui`.

Empezando por las **variables de entorno**, debe asegurarse de que el componente `gitb-ui` define correctamente:
* La variable `TESTBED_HOME_LINK`, que define la ruta pública completa a la que acceden los usuarios para llegar a la Test Bed. Actualmente está establecida como `%s`.
* La variable `AUTHENTICATION_COOKIE_PATH`, que define la ruta a la que se asigna la cookie de sesión de los usuarios. Actualmente está establecida como `%s`.
* (Opcional) La variable `WEB_CONTEXT_ROOT`, que define la raíz de contexto web interna del componente `gitb-ui`. Actualmente está establecida como `%s`.

Respecto a estas variables, asegúrese de que:
1. Todas las variables tienen los valores que espera.
2. La variable `TESTBED_HOME_LINK` termina con el valor de `AUTHENTICATION_COOKIE_PATH`.
3. Si define un `WEB_CONTEXT_ROOT` y [utiliza un proxy inverso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy), asegúrese de que el proxy asigna correctamente entre la ruta pública y la interna.
4. No hay barras finales adicionales en ninguna de estas propiedades que las hagan incoherentes.

Si está seguro de que estas variables están bien configuradas, la causa restante sería un **proxy inverso o un cortafuegos mal configurados**. Los eventos enviados por el servidor son respuestas HTTP prolongadas normales (de tipo `text/event-stream`), por lo que debe asegurarse de que:
* Ningún proxy o cortafuegos bloquea ni finaliza las respuestas HTTP prolongadas (revise los tiempos de espera de lectura o de inactividad del proxy, que deberían establecerse en al menos unos minutos).
* Ningún proxy almacena en búfer ni comprime las respuestas de la Test Bed (consulte las recomendaciones para desactivar el búfer del proxy).
* El proxy transmite la cookie de sesión de los usuarios al componente `gitb-ui`.

Tenga en cuenta que, cuando los usuarios abren muchas pestañas de la Test Bed en el navegador mediante HTTP/1.1 sin cifrar, los navegadores limitan el número de conexiones por sitio (normalmente a 6), lo que puede provocar retrasos. Utilizar **HTTP/2** en su proxy inverso evita esta limitación. Según la configuración, también puede encontrar errores relevantes en la pestaña de supervisión de red de su navegador.

Para más información, puede consultar la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) y, en concreto, las secciones sobre [determinar la URL de acceso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), [preparar la configuración básica](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), [configuración de un proxy inverso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) y [configuración del cortafuegos](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
