Pretvīrusu skenēšanas pakalpojums pašlaik ir **atspējots**. Tā kā darbojaties **produkcijas režīmā**,
tas tiek uzskatīts par svarīgu ievainojamību, kas jānovērš.

#### Kāda ir ietekme?

Atspējots pretvīrusu skenēšanas pakalpojums neradīs kļūdas, taču nozīmē, ka lietotāju failu augšupielādes pašlaik netiek
skenētas. Šādas augšupielādes ir:

* Kopienas administratoru veiktā **testu komplektu** augšupielāde.
* **Konfigurācijas īpašības** visos līmeņos (joma, organizācija, sistēma, deklarācija) ar `binary` veidu.
* **Administratoru augšupielādes**, piemēram, kopienas un sistēmas resursi, nozīmītes un datu arhīvi.
* **Testa sesiju ievades** `interact` soļiem, kas ir failu augšupielādes.

Tā kā darbojaties **produkcijas režīmā**, tiek pieņemts, ka Jūsu Test Bed instancei piekļūst galalietotāji.
Atkarībā no testu konfigurācijas Jūs varat būt neaizsargāts pret ļaunprātīgiem failiem, ko augšupielādē lietotāji, kas nav administratori,
un kas paliks nepamanīti.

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
