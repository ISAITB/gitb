Mukautettujen [testipalvelujen](https://www.itb.ec.europa.eu/docs/services/latest/) takaisinkutsut ovat **käytössä**, ja **API-avaimet** ovat **valinnaisia**. Tällaisia takaisinkutsuja tehdään testisessioiden aikana, jotta:

- testimoottori voidaan ilmoittaa suorittamaan odottavat `receive`-vaiheet (tai käsittelijällä toteutetut `interact`-vaiheet) loppuun.
- lähetetään viestejä, jotka lisätään **testisession lokiin**.

Nykyinen asetus tarkoittaa, että:

- REST-takaisinkutsut ovat %s.
- SOAP-takaisinkutsut ovat %s.
- Testipalvelut voivat lähettää HTTP-otsakkeen `ITB-API-KEY` API-avaimensa kanssa tehdessään takaisinkutsuja. Jos API-avain annetaan, se tarkistetaan, ja takaisinkutsu hylätään, jos avain on virheellinen. Jos API-avainta ei anneta, takaisinkutsu hyväksytään silti.

Tämä on **siirtymävaihe**, jonka aikana olemassa olevat testipalvelut voidaan päivittää asteittain lähettämään API-avaimensa.

#### Mitä tämä tarkoittaa?

Kun API-avaimet ovat valinnaisia, ulkoinen palvelu voi lähettää ilmoituksen mihin tahansa aktiiviseen testisessioon, kunhan se tuntee sen tunnisteen. Tämän vuoksi asetusta tulisi pitää väliaikaisena.

Takaisinkutsut, jotka hyväksytään ilman API-avainta, kirjataan varoituksina **testimoottorin lokiin** (kerran testisessiota ja lähettäjää kohden). Niitä ei sisällytetä testisessioiden lokeihin. Näin voidaan tunnistaa palvelut, joita on vielä päivitettävä.

#### Miten siirtymävaihe päätetään?

Kun kaikki testipalvelut lähettävät API-avaimensa, poista valinta **API-avaimet ovat valinnaisia**, jolloin API-avaimet vaaditaan kaikille takaisinkutsuille. Voit tarkastella ja hallita testipalvelujen takaisinkutsuasetuksia [järjestelmänhallinnan näkymässä](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Voit myös hallita takaisinkutsuja komponentin `gitb-ui` ympäristömuuttujilla seuraavasti:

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

Lisätietoja käytettävissä olevista ympäristömuuttujista on [tuotantoasennusoppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
