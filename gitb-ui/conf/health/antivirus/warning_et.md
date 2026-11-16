Viirusetõrje skannimisteenus on praegu **keelatud**. Kuna töötate **tootmisrežiimis**,
loetakse see oluliseks kõrvaldatavaks haavatavuseks. 

#### Milline on mõju?

Keelatud viirusetõrje skannimisteenus ei tekita vigu, kuid tähendab, et kasutajate üleslaaditud faile praegu
ei skannita. Selliste üleslaadimiste hulka kuuluvad:

* Kogukonna administraatorite **testikomplektid**.
* Kõigi tasandite (valdkond, organisatsioon, süsteem, deklaratsioon) **konfiguratsiooniomadused**, mis on tüübist `binary`.
* **Administraatorite üleslaadimised**, nagu kogukonna ja süsteemi ressursid, märgid ja andmearhiivid.
* **Testsessiooni sisendid** `interact`-sammude jaoks, mis on failide üleslaadimised. 

Arvestades, et töötate **tootmisrežiimis**, eeldatakse, et lõppkasutajad pääsevad teie Test Bedi eksemplarile juurde.
Olenevalt teie testide seadistusest võite olla haavatav administraatorist erinevate kasutajate üleslaaditud
pahatahtlike failide suhtes, mis jäävad avastamata.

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
