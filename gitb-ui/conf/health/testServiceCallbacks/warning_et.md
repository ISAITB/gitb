[Kohandatud testteenuste](https://www.itb.ec.europa.eu/docs/services/latest/) tagasikutsed on **lubatud**, kuid kehtivate **API võtmete** esitamist ei nõuta. Selliseid tagasikutseid tehakse testsessioonide ajal, et:

- Teavitada testmootorit ootel `receive`-sammude (või töötlejaga lubatud `interact`-sammude) lõpetamisest.
- Saata sõnumeid, mis lisatakse **testsessiooni logisse**.

Praegune seadistus tähendab, et:

- REST-tagasikutsed on %s.
- SOAP-tagasikutsed on %s.
- Testteenused ei pea tagasikutsete tegemiseks esitama kehtivat API võtit.

Kuna töötate **tootmisrežiimis**, loetakse see võimalikuks kõrvaldatavaks haavatavuseks.

#### Milline on mõju?

Kui testteenuse tagasikutse API-d on lubatud, kuid API võtmeid ei nõuta, võib väline teenus saata teavituse mis tahes aktiivse testsessiooni kohta, kui ta teab selle testsessiooni tunnust. Lisaks, isegi kui konkreetsed testsessioonid ei ole mõjutatud, töötleb testmootor oma tagasikutse API-del saabuvaid päringuid enne nende tagasilükkamist, mis toob kaasa tarbetu ressursikasutuse.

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

