Usługa e-mail (SMTP) jest obecnie **wyłączona**. Ponieważ instancja działa w **trybie produkcyjnym**, warto rozważyć
włączenie wiadomości e-mail.

W przypadku instancji Test Bed działającej w **trybie produkcyjnym** włączenie wiadomości e-mail jest zalecane, zwłaszcza aby umożliwić
użytkownikom korzystanie z funkcji **kontakt z wsparciem** w Test Bed.

#### Jak włączyć usługę?

Aby wyświetlić, zarządzać i testować ustawienia e-mail, przejdź do [ekranu administracji systemem](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Można też ustawić ustawienia e-mail zmiennymi środowiskowymi komponentu `gitb-ui` w następujący sposób:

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

Więcej informacji o dostępnych zmiennych środowiskowych znajduje się w [sekcji dotyczącej e-mail](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
[przewodnika instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
