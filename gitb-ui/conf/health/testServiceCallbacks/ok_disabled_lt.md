[Pasirinktinių testavimo paslaugų](https://www.itb.ec.europa.eu/docs/services/latest/) atgaliniai iškvietimai **išjungti**. Tokie atgaliniai iškvietimai būtų atliekami testavimo sesijų metu, kad:

- Praneštų testavimo varikliui apie laukiančių `receive` žingsnių (arba tvarkykles naudojančių `interact` žingsnių) užbaigimą.
- Siųstų pranešimus, pridedamus į **testavimo sesijos žurnalą**.

#### Kaip valdyti atgalinių iškvietimų nustatymus?

Norėdami peržiūrėti ir valdyti testavimo paslaugų atgalinių iškvietimų nustatymus, eikite į [sistemos administravimo ekraną](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Arba atgalinius iškvietimus galite valdyti ir aplinkos kintamaisiais, nustatytais `gitb-ui` komponentui, taip:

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

Daugiau informacijos apie galimus aplinkos kintamuosius rasite [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
