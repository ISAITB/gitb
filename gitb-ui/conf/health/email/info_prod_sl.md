Storitev e-pošte (SMTP) je trenutno **onemogočena**. Ker deluje **produkcijski način**, je smiselno
razmisliti o omogočitvi e-pošte. 

Pri primerku orodja Test Bed, ki deluje v **produkcijskem načinu**, je omogočitev e-pošte lahko zaželena, zlasti da uporabniki lahko uporabljajo
funkcijo **stik s podporo** orodja Test Bed.

#### Kako omogočiti storitev?

Nastavitve e-pošte si lahko ogledate, jih upravljate in preizkusite na [zaslonu sistemske administracije](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Nastavitve e-pošte lahko določite tudi prek spremenljivk okolja komponente `gitb-ui` na naslednji način:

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

Več informacij o razpoložljivih spremenljivkah okolja je v [razdelku o e-poštnih obvestilih in podpori](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
