Sähköpostipalvelu (SMTP) on tällä hetkellä **poissa käytöstä**. Koska ympäristö toimii **tuotantotilassa**, sähköpostien
käyttöönottoa kannattaa harkita.

**Tuotantotilassa** toimivassa Test Bed -ympäristössä sähköpostien käyttöönotto voi olla toivottavaa erityisesti siksi, että käyttäjät voivat
käyttää Test Bedin **Ota yhteyttä tukeen** -ominaisuutta.

#### Miten palvelu otetaan käyttöön?

Sähköpostiasetuksia voi tarkastella, hallita ja testata [järjestelmän ylläpitonäkymässä](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Vaihtoehtoisesti sähköpostiasetukset voi määrittää `gitb-ui`-komponentin ympäristömuuttujilla seuraavasti:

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

Lisätietoja käytettävissä olevista ympäristömuuttujista on [sähköpostia käsittelevässä osiossa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
[tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
