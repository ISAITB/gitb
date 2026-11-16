[Mukautettujen testipalvelujen](https://www.itb.ec.europa.eu/docs/services/latest/) takaisinkutsut ovat **käytössä**, mutta kelvollisia **API-avaimia** ei vaadita. Tällaisia kutsuja tehdään testi-istuntojen aikana:

- Ilmoittamaan testimoottorille odottavien `receive`-vaiheiden (tai käsittelijällä varustettujen `interact`-vaiheiden) päättämisestä.
- Lähettämään viestejä **testi-istunnon lokiin** lisättäväksi.

Nykyiset asetukset tarkoittavat, että:

- REST-takaisinkutsut ovat %s.
- SOAP-takaisinkutsut ovat %s.
- Testipalvelujen ei tarvitse antaa kelvollista API-avainta takaisinkutsujen tekemiseksi.

API-avainten poistaminen käytöstä on odotettu asetus, koska ympäristö toimii tällä hetkellä **kehitystilassa**. Tuotantoympäristössä on erittäin suositeltavaa, vaikkakaan ei pakollista, poistaa käyttämättömät takaisinkutsurajapinnat käytöstä ja vaatia API-avaimet, jos takaisinkutsuja odotetaan.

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
