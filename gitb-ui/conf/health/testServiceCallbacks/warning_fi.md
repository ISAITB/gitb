[Mukautettujen testipalvelujen](https://www.itb.ec.europa.eu/docs/services/latest/) takaisinkutsut ovat **käytössä**, mutta kelvollisia **API-avaimia** ei vaadita. Tällaisia kutsuja tehdään testi-istuntojen aikana:

- Ilmoittamaan testimoottorille odottavien `receive`-vaiheiden (tai käsittelijällä varustettujen `interact`-vaiheiden) päättämisestä.
- Lähettämään viestejä **testi-istunnon lokiin** lisättäväksi.

Nykyiset asetukset tarkoittavat, että:

- REST-takaisinkutsut ovat %s.
- SOAP-takaisinkutsut ovat %s.
- Testipalvelujen ei tarvitse antaa kelvollista API-avainta takaisinkutsujen tekemiseksi.

Koska ympäristö toimii **tuotantotilassa**, tätä pidetään mahdollisena haavoittuvuutena, joka tulee korjata.

#### Mikä on vaikutus?

Kun testipalvelujen takaisinkutsurajapinnat ovat käytössä mutta API-avaimia ei vaadita, ulkoinen palvelu voi lähettää ilmoituksen mille tahansa aktiiviselle testi-istunnolle, kunhan se tietää istunnon tunnisteen. Lisäksi, vaikka tiettyihin testi-istuntoihin ei kohdistuisi vaikutusta, testimoottori käsittelee takaisinkutsurajapintoihinsa saapuvat pyynnöt ennen niiden hylkäämistä, mikä johtaa tarpeettomaan resurssien käyttöön.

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
