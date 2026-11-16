De service voor antivirusscans is momenteel **uitgeschakeld**. Dit is geen probleem, aangezien u op dit moment in de **ontwikkelmodus** werkt. Wanneer de service is ingeschakeld, scant deze alle bestandsuploads, zoals:

* **Testsuites** door community-beheerders.
* **Configuratie-eigenschappen** op alle niveaus (domein, organisatie, systeem, verklaring) van het type `binary`.
* **Uploads door beheerders**, zoals bronnen van de community en het systeem, badges en gegevensarchieven.
* **Testsessie-invoer** voor `interact`-stappen die bestandsuploads zijn.

Een instantie van het Test Bed die voor eindgebruikers beschikbaar is, moet in de **productiemodus** draaien. Voor een productie-instantie wordt sterk aanbevolen, hoewel niet verplicht, de service voor antivirusscans in te schakelen.

#### Hoe schakelt u de service in?

De antivirusservice wordt beheerd via omgevingsvariabelen. Om de service in te schakelen past u de configuratie van het onderdeel `gitb-ui` als volgt aan (uitgaande van het gebruik van Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Zet op true om de service in te schakelen.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Het hostadres waarop de antivirusservice bereikbaar is voor gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # De poort waarop de antivirusservice luistert.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Meer informatie vindt u in de [sectie over antivirusscans](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
van de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).

