Služba e-mailu (SMTP) je aktuálně **zakázána**. Vzhledem k tomu, že běžíte v **produkčním režimu**, stojí za zvážení
povolit e-maily.

U instance Test Bed běžící v **produkčním režimu** může být povolení e-mailů žádoucí zejména proto, aby uživatelé mohli
využívat funkci **kontaktovat podporu** v Test Bed.

#### Jak službu povolit?

Pro zobrazení, správu a testování nastavení e-mailu přejděte na [obrazovku správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Nastavení e-mailu můžete také zadat prostřednictvím proměnných prostředí komponenty `gitb-ui` takto:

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

Další informace o dostupných proměnných prostředí najdete v [části o e-mailu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
[průvodce instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
