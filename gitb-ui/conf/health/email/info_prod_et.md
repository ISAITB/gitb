E-posti (SMTP) teenus on praegu **keelatud**. Kuna töötate **tootmisrežiimis**, tasub
kaaluda e-kirjade lubamist. 

**Tootmisrežiimis** töötava Test Bedi eksemplari puhul võib e-kirjade lubamine olla soovitav, eriti selleks, et kasutajad saaksid kasutada
Test Bedi funktsiooni **Võta ühendust toega**.

#### Kuidas teenust lubada?

E-posti seadete vaatamiseks, haldamiseks ja testimiseks minge [süsteemihalduse vaatesse](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Teise võimalusena saate e-posti seaded määrata ka komponendil `gitb-ui` seatud keskkonnamuutujate kaudu järgmiselt:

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

Lisateavet saadaolevate keskkonnamuutujate kohta leiate [e-postiga seotud jaotisest](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
[tootmispaigalduse juhendis](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
