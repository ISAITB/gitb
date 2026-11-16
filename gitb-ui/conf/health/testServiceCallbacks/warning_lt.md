[Pasirinktinių testavimo paslaugų](https://www.itb.ec.europa.eu/docs/services/latest/) atgaliniai iškvietimai **įjungti**, bet nereikalaujama pateikti galiojančių **API raktų**. Tokie atgaliniai iškvietimai atliekami testavimo sesijų metu, kad:

- Praneštų testavimo varikliui apie laukiančių `receive` žingsnių (arba tvarkykles naudojančių `interact` žingsnių) užbaigimą.
- Siųstų pranešimus, pridedamus į **testavimo sesijos žurnalą**.

Dabartinė konfigūracija reiškia, kad:

- REST atgaliniai iškvietimai yra %s.
- SOAP atgaliniai iškvietimai yra %s.
- Testavimo paslaugos neprivalo pateikti galiojančio API rakto atgaliniams iškvietimams atlikti.

Kadangi veikiate **gamybos režimu**, tai laikoma galimu pažeidžiamumu, kurį reikia pašalinti.

#### Kokia įtaka?

Kai testavimo paslaugų atgalinių iškvietimų API įjungti, bet API raktų nereikalaujama, išorinė paslauga gali išsiųsti pranešimą bet kuriai aktyviai testavimo sesijai, jei žino jos identifikatorių. Be to, net jei konkrečios testavimo sesijos nepaveikiamos, testavimo variklis apdoros gaunamas užklausas savo atgalinių iškvietimų API prieš jas atmesdamas, todėl bus nereikalingai naudojami ištekliai.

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
