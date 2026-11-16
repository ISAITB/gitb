Callbacks van [aangepaste testservices](https://www.itb.ec.europa.eu/docs/services/latest/) zijn **ingeschakeld**, maar er is geen geldige **API-sleutel** vereist om ze uit te voeren. Dergelijke callbacks worden tijdens testsessies gedaan om:

- De testengine te informeren dat openstaande `receive`-stappen (of door een afhandelaar ondersteunde `interact`-stappen) kunnen worden afgerond.
- Berichten te verzenden die aan het **logboek van de testsessie** moeten worden toegevoegd.

De huidige configuratie betekent dat:

- REST-callbacks %s zijn.
- SOAP-callbacks %s zijn.
- Testservices geen geldige API-sleutel hoeven op te geven om callbacks te doen.

Aangezien u in de **productiemodus** werkt, wordt dit beschouwd als een mogelijke kwetsbaarheid die moet worden verholpen.

#### Wat is de impact?

Wanneer callback-API's voor testservices zijn ingeschakeld maar er geen API-sleutels vereist zijn, kan een externe service een melding sturen voor elke actieve testsessie zolang deze de identifier van de testsessie kent. Bovendien verwerkt de testengine, zelfs als specifieke testsessies niet worden getroffen, binnenkomende verzoeken op haar callback-API's voordat ze worden geweigerd, wat onnodig resourcegebruik veroorzaakt.

#### Hoe beheert u de instellingen voor callbacks?

Om de instellingen voor callbacks van testservices te bekijken en te beheren, gaat u naar het [scherm voor systeembeheer](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

U kunt callbacks ook beheren via omgevingsvariabelen die op het onderdeel `gitb-ui` zijn ingesteld, als volgt:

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

Meer informatie over de beschikbare omgevingsvariabelen vindt u in de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

