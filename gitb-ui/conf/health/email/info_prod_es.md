El servicio de correo electrónico (SMTP) está actualmente **desactivado**. Dado que se ejecuta en **modo de producción**, sería conveniente considerar la activación de los correos electrónicos.

En una instancia de la Test Bed que se ejecuta en **modo de producción**, puede ser conveniente activar los correos electrónicos, sobre todo para permitir a los usuarios utilizar la función de **contactar con soporte** de la Test Bed.

#### ¿Cómo activar el servicio?

Para consultar, gestionar y probar la configuración de correo electrónico, acceda a la [pantalla de administración del sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Como alternativa, también puede establecer la configuración de correo electrónico mediante variables de entorno definidas en el componente `gitb-ui` de la siguiente manera:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - EMAIL_ENABLED=true
     - EMAIL_SMTP_HOST=mail.my.org
     - EMAIL_SMTP_PORT=25
     - EMAIL_SMTP_AUTH_ENABLED=true
     - EMAIL_SMTP_AUTH_USERNAME=a_username
     - EMAIL_SMTP_AUTH_PASSWORD=a_password
     - EMAIL_FROM=contact@my.org
     - EMAIL_TO=support@my.org
  ...
```

Encontrará más información sobre las variables de entorno disponibles en la [sección sobre correo electrónico](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support) de la [guía de instalación en producción](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
