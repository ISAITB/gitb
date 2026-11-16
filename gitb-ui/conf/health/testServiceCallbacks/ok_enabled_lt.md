[Pasirinktinių testavimo paslaugų](https://www.itb.ec.europa.eu/docs/services/latest/) atgaliniai iškvietimai **įjungti** ir reikalauja pateikti galiojančius **API raktus**. Tokie atgaliniai iškvietimai atliekami testavimo sesijų metu, kad:

- Praneštų testavimo varikliui apie laukiančių `receive` žingsnių (arba tvarkykles naudojančių `interact` žingsnių) užbaigimą.
- Siųstų pranešimus, pridedamus į **testavimo sesijos žurnalą**.

Dabartinė konfigūracija reiškia, kad:

- REST atgaliniai iškvietimai yra %s.
- SOAP atgaliniai iškvietimai yra %s.
- Atgaliniams iškvietimams atlikti testavimo paslaugos turi įtraukti HTTP antraštę `ITB-API-KEY` su galiojančiu API raktu.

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
