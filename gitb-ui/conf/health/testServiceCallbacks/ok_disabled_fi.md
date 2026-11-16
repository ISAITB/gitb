[Mukautettujen testipalvelujen](https://www.itb.ec.europa.eu/docs/services/latest/) takaisinkutsut ovat **poissa käytöstä**. Tällaisia kutsuja tehtäisiin testi-istuntojen aikana:

- Ilmoittamaan testimoottorille odottavien `receive`-vaiheiden (tai käsittelijällä varustettujen `interact`-vaiheiden) päättämisestä.
- Lähettämään viestejä **testi-istunnon lokiin** lisättäväksi.

#### Miten takaisinkutsuasetuksia hallitaan?

Testipalvelujen takaisinkutsuasetuksia voi tarkastella ja hallita [järjestelmän ylläpitonäkymässä](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Vaihtoehtoisesti takaisinkutsuja voi hallita `gitb-ui`-komponentin ympäristömuuttujilla seuraavasti:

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

Lisätietoja käytettävissä olevista ympäristömuuttujista on [tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
