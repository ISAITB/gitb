Los puntos de conexión de devolución de llamada del motor de pruebas son **direcciones localhost**. Esto significa que los componentes de prueba y los sistemas bajo prueba que llaman al motor de pruebas `gitb-srv` solo pueden hacerlo si se encuentran en el mismo host, lo que normalmente provocará errores si se esperan tales llamadas. Si no se esperan llamadas directas al motor de pruebas, no causará ningún problema.

Las devoluciones de llamada al motor de pruebas se utilizan en dos casos:
* Cuando los casos de prueba **reciben mensajes** de los sistemas bajo prueba.
* Cuando se utilizan [servicios de extensión personalizados](https://www.itb.ec.europa.eu/docs/services/latest/) que aportan datos a los **registros de las sesiones de prueba**.

Los puntos de conexión del motor de pruebas responsables de ello escuchan bajo una `CALLBACK_ROOT_URL` definida como variable del componente `gitb-srv` (suponiendo el uso de Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # La URL raíz de todos los puntos de conexión de devolución de llamada al motor de pruebas.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

La `CALLBACK_ROOT_URL` configurada actualmente es `%s`.

Si espera llamadas al motor de pruebas como las descritas, asegúrese de que esta URL esté correctamente configurada. Tenga en cuenta que el hecho de que el motor de pruebas deba ser accesible públicamente o solo localmente depende de sus casos de prueba y de la forma en que los servicios de prueba de apoyo acceden al motor. Para más información, consulte la [sección sobre la URL de acceso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url) de la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
