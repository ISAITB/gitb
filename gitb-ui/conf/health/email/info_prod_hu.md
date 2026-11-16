Az e-mail- (SMTP-) szolgáltatás jelenleg **le van tiltva**. Mivel **éles módban** fut, érdemes
megfontolni az e-mailek engedélyezését.

Az **éles módban** futó Test Bed-példányon az e-mailek engedélyezése kívánatos lehet, különösen azért, hogy a felhasználók használhassák
a Test Bed **ügyfélszolgálat kapcsolatfelvétel** funkcióját.

#### Hogyan engedélyezhető a szolgáltatás?

Az e-mail-beállítások megtekintéséhez, kezeléséhez és teszteléséhez lépjen a [rendszeradminisztrációs képernyőre](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Az e-mail-beállítások a `gitb-ui` összetevőn megadott környezeti változókkal is beállíthatók az alábbiak szerint:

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

Az elérhető környezeti változókról további információ az [éles telepítési útmutató](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/)
[e-mailekkel kapcsolatos szakaszában](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support) található.
