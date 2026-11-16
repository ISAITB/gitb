El servicio de correo electrónico (SMTP) está activado, pero no funciona correctamente. La comprobación del servicio ha notificado el siguiente error:
```
%s
```

#### ¿Cuál es el impacto?

Las operaciones de la Test Bed seguirán funcionando independientemente de que falle el envío de correos electrónicos. No obstante, hay casos en los que esto puede causar problemas:

* Los correos electrónicos destinados a los administradores, como las notificaciones de autorregistro y los recordatorios de entrada pendiente en las sesiones de prueba, no se enviarán.
* Si el formulario de contacto de soporte está activado (actualmente **%s**), los usuarios recibirán errores al enviarlo.

#### ¿Cómo solucionarlo?

Acceda a la [pantalla de administración del sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) y corrija la configuración de correo electrónico actual. Como solución temporal, también pueden desactivarse los correos electrónicos. Al hacerlo, no se enviarán notificaciones y los usuarios dejarán de ver el enlace de **contactar con soporte**.
