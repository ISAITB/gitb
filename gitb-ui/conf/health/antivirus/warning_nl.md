De service voor antivirusscans is momenteel **uitgeschakeld**. Aangezien u in de **productiemodus** werkt, wordt dit beschouwd als een belangrijke kwetsbaarheid die moet worden verholpen.

#### Wat is de impact?

Een uitgeschakelde service voor antivirusscans geeft geen fouten, maar betekent wel dat de bestandsuploads van gebruikers momenteel niet worden
gescand. Het gaat om de volgende uploads:

* **Testsuites** door community-beheerders.
* **Configuratie-eigenschappen** op alle niveaus (domein, organisatie, systeem, verklaring) van het type `binary`.
* **Uploads door beheerders**, zoals bronnen van de community en het systeem, badges en gegevensarchieven.
* **Testsessie-invoer** voor `interact`-stappen die bestandsuploads zijn.

Aangezien u in de **productiemodus** werkt, wordt ervan uitgegaan dat eindgebruikers uw instantie van het Test Bed gebruiken.
Afhankelijk van de configuratie van uw tests kunt u kwetsbaar zijn voor kwaadaardige bestanden die door niet-beheerders worden geüpload en die onopgemerkt blijven.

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
