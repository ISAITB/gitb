Služba e-mailu (SMTP) je momentálne **zakázaná**. Vzhľadom na to, že bežíte v **produkčnom režime**, 
stojí za to zvážiť povolenie e-mailov. 

Pre inštanciu Test Bed bežiacu v **produkčnom režime** môže byť povolenie e-mailov žiaduce, najmä na umožnenie používateľom využívať
funkciu **Kontaktovať podporu** služby Test Bed.

#### Ako povoliť službu?

Nastavenia e-mailu si môžete zobraziť, spravovať a otestovať na [obrazovke správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Nastavenia e-mailu môžete zadať aj pomocou premenných prostredia komponentu `gitb-ui` takto:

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

Ďalšie informácie o dostupných premenných prostredia nájdete v [sekcii o e-mailových upozorneniach a podpore](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
