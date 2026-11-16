Serviciul de e-mail (SMTP) este în prezent **dezactivat**. Dat fiind că rulați în **modul de producție**, merită luată în considerare activarea e-mailurilor.

Pentru o instanță Test Bed care rulează în **modul de producție**, activarea e-mailurilor poate fi dorită, în special pentru a permite utilizatorilor să folosească funcția **contactați asistența** a Test Bed.

#### Cum se activează serviciul?

Pentru a vizualiza, gestiona și testa setările e-mailului, accesați [ecranul de administrare a sistemului](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativ, puteți seta setările e-mailului și prin variabile de mediu definite pentru componenta `gitb-ui`, după cum urmează:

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

Informații suplimentare despre variabilele de mediu disponibile sunt incluse în [secțiunea privind e-mailul](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
din [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
