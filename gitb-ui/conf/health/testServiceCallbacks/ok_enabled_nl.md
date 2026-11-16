Callbacks van [aangepaste testservices](https://www.itb.ec.europa.eu/docs/services/latest/) zijn **ingeschakeld** en vereisen dat er geldige **API-sleutels** worden opgegeven. Dergelijke callbacks worden tijdens testsessies gedaan om:

- De testengine te informeren dat openstaande `receive`-stappen (of door een afhandelaar ondersteunde `interact`-stappen) kunnen worden afgerond.
- Berichten te verzenden die aan het **logboek van de testsessie** moeten worden toegevoegd.

De huidige configuratie betekent dat:

- REST-callbacks %s zijn.
- SOAP-callbacks %s zijn.
- Testservices de HTTP-header `ITB-API-KEY` met een geldige API-sleutel moeten opnemen om callbacks te doen.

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

