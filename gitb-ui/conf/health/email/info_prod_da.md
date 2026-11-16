Tjenesten til e-mail (SMTP) er i øjeblikket **deaktiveret**. Da Test Bed kører i **produktionstilstand**, bør det overvejes at aktivere e-mails.

For en Test Bed-installation i **produktionstilstand** kan det være ønskeligt at aktivere e-mails, især for at give brugerne mulighed for at anvende Test Bed's funktion **Kontakt support**.

#### Hvordan aktiveres tjenesten?

For at se, administrere og teste e-mailindstillinger gås til [skærmen for systemadministration](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativt kan e-mailindstillinger også angives via miljøvariabler for komponenten `gitb-ui` som følger:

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

Yderligere oplysninger om de tilgængelige miljøvariabler findes i [afsnittet om e-mail](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
