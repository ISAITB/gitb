Callbacks van [aangepaste testservices](https://www.itb.ec.europa.eu/docs/services/latest/) zijn **ingeschakeld**, waarbij **API-sleutels** **optioneel** zijn. Dergelijke callbacks worden tijdens testsessies gedaan om:

- de testengine te informeren dat openstaande `receive`-stappen (of door een handler ondersteunde `interact`-stappen) kunnen worden afgerond.
- berichten te versturen die aan het **testsessielogboek** worden toegevoegd.

De huidige configuratie betekent dat:

- REST-callbacks %s zijn.
- SOAP-callbacks %s zijn.
- Testservices kunnen de HTTP-header `ITB-API-KEY` met hun API-sleutel meesturen bij het doen van callbacks. Indien meegegeven, wordt de API-sleutel gecontroleerd en wordt de callback geweigerd als hij ongeldig is. Indien geen API-sleutel wordt meegegeven, wordt de callback nog steeds geaccepteerd.

Dit is een **overgangsfase** die bedoeld is om bestaande testservices geleidelijk bij te werken zodat ze hun API-sleutel meegeven.

#### Wat is de impact?

Zolang API-sleutels optioneel zijn, kan een externe service een melding sturen voor elke actieve testsessie, zolang die de identificatie van de testsessie kent. Daarom moet deze instelling als tijdelijk worden beschouwd.

Callbacks die zonder API-sleutel worden geaccepteerd, worden als waarschuwingen in het **logboek van de testengine** vermeld (eenmaal per testsessie en per aanroeper). Ze worden niet opgenomen in de testsessielogboeken. Zo kunt u de services herkennen die nog moeten worden bijgewerkt.

#### Hoe voltooit u de overgang?

Zodra alle testservices hun API-sleutel meegeven, schakelt u de optie **API-sleutels zijn optioneel** uit, zodat voor alle callbacks API-sleutels vereist zijn. U kunt de callbackinstellingen van testservices bekijken en beheren op het [scherm systeembeheer](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

U kunt callbacks ook beheren via omgevingsvariabelen die op de component `gitb-ui` worden ingesteld, als volgt:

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

Meer informatie over de beschikbare omgevingsvariabelen vindt u in de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
