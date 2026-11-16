Viirusetõrje skannimisteenus on praegu **keelatud**. Seda ei peeta probleemiks, kuna töötate praegu
**arendusrežiimis**. Lubamisel skannib teenus kõiki failide üleslaadimisi, näiteks:

* Kogukonna administraatorite **testikomplektid**.
* Kõigi tasandite (valdkond, organisatsioon, süsteem, deklaratsioon) **konfiguratsiooniomadused**, mis on tüübist `binary`.
* **Administraatorite üleslaadimised**, nagu kogukonna ja süsteemi ressursid, märgid ja andmearhiivid.
* **Testsessiooni sisendid** `interact`-sammude jaoks, mis on failide üleslaadimised. 

Test Bedi eksemplar, mis on lõppkasutajatele avatud, peaks töötama **tootmisrežiimis**. Tootmiseksemplari puhul
on tungivalt soovitatav, kuigi mitte kohustuslik, viirusetõrje skannimisteenus lubada.

#### Kuidas teenust lubada?

Viirusetõrjeteenust hallatakse keskkonnamuutujate kaudu. Teenuse lubamiseks tuleks komponendi `gitb-ui` seadistust
kohandada järgmiselt (eeldades Docker Compose'i kasutamist):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Teenuse lubamiseks määrake väärtuseks true.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Hostiaadress, mille kaudu gitb-ui saab viirusetõrje skannimisteenusele ligi.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Port, mida viirusetõrje skannimisteenus kuulab.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Lisateavet leiate [viirusetõrjega seotud jaotisest](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[tootmispaigalduse juhendis](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).

