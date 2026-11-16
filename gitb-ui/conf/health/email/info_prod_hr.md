Usluga e-pošte (SMTP) trenutačno je **onemogućena**. Budući da radite u **produkcijskom načinu**, vrijedi
razmotriti omogućavanje e-pošte. 

Za instancu sustava Test Bed koja radi u **produkcijskom načinu**, omogućavanje e-pošte može biti poželjno, posebno kako bi korisnici mogli koristiti
značajku **Kontaktirajte podršku** sustava Test Bed.

#### Kako omogućiti uslugu?

Za pregled, upravljanje i testiranje postavki e-pošte otvorite [zaslon administracije sustava](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativno, postavke e-pošte možete definirati i putem varijabli okruženja komponente `gitb-ui` na sljedeći način:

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

Više informacija o dostupnim varijablama okruženja nalazi se u [odjeljku o e-pošti](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
