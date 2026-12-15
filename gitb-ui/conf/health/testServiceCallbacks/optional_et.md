Kohandatud [testteenuste](https://www.itb.ec.europa.eu/docs/services/latest/) tagasikutsed on **lubatud** ning **API võtmed** on **valikulised**. Selliseid tagasikutseid tehakse testimise ajal selleks, et:

- teavitada testimootorit, et ootel olevad `receive`-sammud (või käsitlejaga `interact`-sammud) saab lõpule viia.
- saata sõnumeid, mis lisatakse **testseansi logisse**.

Praegune seadistus tähendab, et:

- REST-tagasikutsed on %s.
- SOAP-tagasikutsed on %s.
- Testteenused võivad tagasikutse tegemisel lisada HTTP-päise `ITB-API-KEY` koos oma API võtmega. Kui API võti on esitatud, kontrollitakse seda ja tagasikutse lükatakse tagasi, kui see on kehtetu. Kui API võtit ei esitata, aktsepteeritakse tagasikutse siiski.

See on **üleminekuperiood**, mis võimaldab olemasolevaid testteenuseid järk-järgult uuendada nii, et need esitaksid oma API võtme.

#### Mida see tähendab?

Kuni API võtmed on valikulised, võib väline teenus saata teavituse mistahes aktiivsesse testseansisse, kui ta teab selle identifikaatorit. Seetõttu tuleks seda seadistust pidada ajutiseks.

API võtmeta aktsepteeritud tagasikutsed kuvatakse hoiatustena **testimootori logis** (üks kord testseansi ja väljakutsuja kohta). Neid ei lisata testseansside logidesse. Nii saab tuvastada teenused, mida on veel vaja uuendada.

#### Kuidas üleminekut lõpetada?

Kui kõik testteenused esitavad oma API võtme, lülitage välja valik **API võtmed on valikulised**, et kõigi tagasikutsete jaoks oleks API võti nõutav. Testteenuste tagasikutsete seadistusi saab vaadata ja hallata [süsteemihalduse vaates](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Tagasikutseid saab hallata ka komponendile `gitb-ui` määratud keskkonnamuutujate kaudu järgmiselt:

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
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Saadaval olevate keskkonnamuutujate kohta leiate lisateavet [tootmise paigaldusjuhendist](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
