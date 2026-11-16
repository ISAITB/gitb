Atpakaļizsaukumi no [pielāgotiem testa pakalpojumiem](https://www.itb.ec.europa.eu/docs/services/latest/) ir **iespējoti** un pieprasa derīgas **API atslēgas**. Šādus izsaukumus veic testa sesiju laikā, lai:

- Paziņotu testa dzinējam pabeigt gaidošos `receive` soļus (vai ar apstrādātāju iespējotus `interact` soļus).
- Nosūtītu ziņojumus pievienošanai **testa sesijas žurnālam**.

Pašreizējā konfigurācija nozīmē, ka:

- REST atpakaļizsaukumi: %s.
- SOAP atpakaļizsaukumi: %s.
- Testa pakalpojumiem atpakaļizsaukumos jāiekļauj HTTP galvene `ITB-API-KEY` ar derīgu API atslēgu.

#### Kā pārvaldīt atpakaļizsaukumu iestatījumus?

Lai skatītu un pārvaldītu testa pakalpojumu atpakaļizsaukumu iestatījumus, atveriet [sistēmas administrēšanas ekrānu](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Atpakaļizsaukumu iestatījumus varat pārvaldīt arī ar vides mainīgajiem, kas iestatīti komponentam `gitb-ui`, šādi:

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

Plašāka informācija par pieejamajiem vides mainīgajiem ir pieejama [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

