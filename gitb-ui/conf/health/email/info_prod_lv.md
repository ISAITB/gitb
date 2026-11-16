E-pasta (SMTP) pakalpojums pašlaik ir **atspējots**. Tā kā darbojaties **produkcijas režīmā**, būtu
vērts apsvērt e-pastu iespējošanu.

**Produkcijas režīmā** darbojošai Test Bed instancei e-pastu iespējošana var būt vēlama, īpaši lai lietotāji varētu izmantot
Test Bed funkciju **sazināties ar atbalstu**.

#### Kā iespējot pakalpojumu?

Lai skatītu, pārvaldītu un pārbaudītu e-pasta iestatījumus, atveriet [sistēmas administrēšanas ekrānu](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Varat arī iestatīt e-pasta iestatījumus ar vides mainīgajiem, kas iestatīti komponentam `gitb-ui`, šādi:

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

Plašāka informācija par pieejamajiem vides mainīgajiem ir pieejama [e-pasta sadaļā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
[produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
