El servicio de análisis antivirus está actualmente **desactivado**. No se considera un problema, ya que actualmente se ejecuta en **modo de desarrollo**. Cuando esté activado, el servicio analizará todas las cargas de archivos, como:

* **Conjuntos de pruebas** cargados por los administradores de la comunidad.
* **Propiedades de configuración** de todos los niveles (dominio, organización, sistema, declaración) que sean de tipo `binary`.
* **Cargas de los administradores**, como recursos de la comunidad y del sistema, insignias y archivos de datos.
* **Entradas de las sesiones de prueba** para los pasos `interact` que son cargas de archivos.

Una instancia de la Test Bed expuesta a los usuarios finales debe funcionar en **modo de producción**. En una instancia de producción se recomienda encarecidamente, aunque no es obligatorio, activar el servicio de análisis antivirus.

#### ¿Cómo activar el servicio?

El servicio antivirus se gestiona mediante variables de entorno. Para activarlo, debe adaptar la configuración del componente `gitb-ui` de la siguiente manera (suponiendo el uso de Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Establezca true para activar el servicio.
     - ANTIVIRUS_SERVER_ENABLED = true
     # La dirección del host en la que gitb-ui puede acceder al servicio antivirus.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # El puerto en el que escucha el servicio antivirus.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Encontrará más información en la [sección sobre antivirus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning) de la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
