Pretvīrusu skenēšanas pakalpojums pašlaik ir **atspējots**. Tas netiek uzskatīts par problēmu, jo pašlaik darbojaties
**izstrādes režīmā**. Kad pakalpojums būs iespējots, tas skenēs visas failu augšupielādes, piemēram:

* Kopienas administratoru veiktā **testu komplektu** augšupielāde.
* **Konfigurācijas īpašības** visos līmeņos (joma, organizācija, sistēma, deklarācija) ar `binary` veidu.
* **Administratoru augšupielādes**, piemēram, kopienas un sistēmas resursi, nozīmītes un datu arhīvi.
* **Testa sesiju ievades** `interact` soļiem, kas ir failu augšupielādes.

Test Bed instancei, kas ir pieejama galalietotājiem, jādarbojas **produkcijas režīmā**. Produkcijas instancei
ļoti ieteicams, kaut arī nav obligāti, iespējot pretvīrusu skenēšanas pakalpojumu.

#### Kā iespējot pakalpojumu?

Pretvīrusu pakalpojumu pārvalda ar vides mainīgajiem. Lai iespējotu pakalpojumu, jāpielāgo komponenta `gitb-ui`
konfigurācija šādi (pieņemot, ka tiek izmantots Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Iestatiet true, lai iespējotu pakalpojumu.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Resursdatora adrese, kurā gitb-ui var piekļūt pretvīrusu skenēšanas pakalpojumam.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Ports, kuru pretvīrusu skenēšanas pakalpojums klausās.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Plašāka informācija ir pieejama [pretvīrusu skenēšanas sadaļā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).

