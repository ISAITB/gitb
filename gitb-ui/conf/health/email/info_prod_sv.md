E-posttjänsten (SMTP) är för närvarande **inaktiverad**. Eftersom instansen körs i **produktionsläge** bör aktivering av e-post övervägas.

För en Test Bed-instans som körs i **produktionsläge** kan det vara önskvärt att aktivera e-post, särskilt för att användare ska kunna använda Test Bed-funktionen **kontakta support**.

#### Hur aktiveras tjänsten?

För att visa, hantera och testa e-postinställningarna, gå till [skärmen för systemadministration](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativt kan e-postinställningarna anges via miljövariabler för komponenten `gitb-ui` enligt följande:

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

Mer information om tillgängliga miljövariabler finns i avsnittet om e-post i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support).
