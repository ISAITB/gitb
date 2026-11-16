Pretvīrusu skenēšanas pakalpojums ir iespējots, taču nedarbojas pareizi. Pakalpojuma pārbaudē tika ziņota šāda kļūda:
```
%s
```

#### Kāda ir ietekme?

Iespējots, bet nedarbojošs pretvīrusu pakalpojums izraisīs **neveiksmi** jebkurai lietotāju failu augšupielādei. Šādas augšupielādes ir:
* Kopienas administratoru veiktā **testu komplektu** augšupielāde.
* **Konfigurācijas īpašības** visos līmeņos (joma, organizācija, sistēma, deklarācija) ar `binary` veidu.
* **Administratoru augšupielādes**, piemēram, kopienas un sistēmas resursi, nozīmītes un datu arhīvi.
* **Testa sesiju ievades** `interact` soļiem, kas ir failu augšupielādes.

Darbības, kas neietver failu augšupielādi, turpinās darboties. Ņemiet vērā, ka darbosies arī tādu testa sesiju izpilde,
kas nepieprasa lietotāju augšupielādes.

#### Kā to novērst?

Pretvīrusu pakalpojums ir iespējots, jo vides mainīgais `ANTIVIRUS_SERVER_ENABLED` ir iestatīts uz `true`.
Ātrs risinājums ir iestatīt to uz `false`, lai īslaicīgi deaktivizētu pretvīrusu skenēšanu.

Lai problēmu novērstu pilnībā, jums jānoskaidro, kāpēc konfigurētais pakalpojums ir bezsaistē vai nav pieejams
komponentam `gitb-ui`. Pašreizējā konfigurācija (definēta ar vides mainīgajiem) ir šāda:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Pārliecinieties, ka Jūsu pretvīrusu pakalpojums darbojas un ir pieejams komponentam `gitb-ui` atbilstoši norādītajiem vides
mainīgajiem. Varat arī skatīt [pretvīrusu skenēšanas sadaļu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
