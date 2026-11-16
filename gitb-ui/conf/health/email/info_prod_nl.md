De e-mailservice (SMTP) is momenteel **uitgeschakeld**. Aangezien u in de **productiemodus** werkt, is het de moeite waard om te overwegen e-mails in te schakelen.

Voor een instantie van het Test Bed die in de **productiemodus** draait, kan het inschakelen van e-mails wenselijk zijn, met name zodat gebruikers de functie **contact opnemen met ondersteuning** van het Test Bed kunnen gebruiken.

#### Hoe schakelt u de service in?

Om uw e-mailinstellingen te bekijken, beheren en testen, gaat u naar het [scherm voor systeembeheer](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

U kunt de e-mailinstellingen ook instellen via omgevingsvariabelen van het onderdeel `gitb-ui`, als volgt:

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

Meer informatie over de beschikbare omgevingsvariabelen vindt u in de [sectie over e-mail](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
van de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
