[Kohandatud testteenuste](https://www.itb.ec.europa.eu/docs/services/latest/) tagasikutsed on **lubatud**, kuid kehtivate **API võtmete** esitamist ei nõuta. Selliseid tagasikutseid tehakse testsessioonide ajal, et:

- Teavitada testmootorit ootel `receive`-sammude (või töötlejaga lubatud `interact`-sammude) lõpetamisest.
- Saata sõnumeid, mis lisatakse **testsessiooni logisse**.

Praegune seadistus tähendab, et:

- REST-tagasikutsed on %s.
- SOAP-tagasikutsed on %s.
- Testteenused ei pea tagasikutsete tegemiseks esitama kehtivat API võtit.

API võtmete keelatus on eeldatav seadistus, kuna töötate praegu **arendusrežiimis**. Tootmiseksemplari puhul on tungivalt soovitatav, kuigi mitte kohustuslik, kasutamata tagasikutse API-d keelata ja nõuda API võtmeid, kui tagasikutseid oodatakse.

#### Kuidas tagasikutse seadeid hallata?

Testteenuse tagasikutse seadete vaatamiseks ja haldamiseks minge [süsteemihalduse vaatesse](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Teise võimalusena saate tagasikutseid hallata ka komponendil `gitb-ui` seatud keskkonnamuutujate kaudu järgmiselt:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
  ...
```

Lisateavet saadaolevate keskkonnamuutujate kohta leiate [tootmispaigalduse juhendist](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

