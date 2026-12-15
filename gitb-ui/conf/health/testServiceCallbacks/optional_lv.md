Atpakaļizsaukumi no [pielāgotiem testa pakalpojumiem](https://www.itb.ec.europa.eu/docs/services/latest/) ir **iespējoti**, un **API atslēgas** ir iestatītas kā **neobligātas**. Šādi atpakaļizsaukumi tiek veikti testa sesiju laikā, lai:

- Paziņotu testa dzinējam pabeigt gaidošos `receive` soļus (vai `interact` soļus ar apstrādātāju).
- Nosūtītu ziņojumus, kas jāpievieno **testa sesijas žurnālam**.

Pašreizējā konfigurācija nozīmē, ka:

- REST atpakaļizsaukumi: %s.
- SOAP atpakaļizsaukumi: %s.
- Testa pakalpojumi var iekļaut HTTP galveni `ITB-API-KEY` ar savu API atslēgu, veicot atpakaļizsaukumus. Ja atslēga ir norādīta, tā tiek pārbaudīta, un atpakaļizsaukums tiek noraidīts, ja tā ir nederīga. Ja API atslēga nav norādīta, atpakaļizsaukums joprojām tiek pieņemts.

Šis ir **pārejas posms**, kas paredzēts, lai ļautu esošajiem testa pakalpojumiem pakāpeniski atjaunināties un nodrošināt savu API atslēgu.

#### Kāda ir ietekme?

Kamēr API atslēgas ir neobligātas, ārējais pakalpojums varētu nosūtīt paziņojumu jebkurai aktīvai testa sesijai, ja tam ir zināms tās testa sesijas identifikators. Tāpēc šis iestatījums būtu uzskatāms par pagaidu.

Atpakaļizsaukumi, kas pieņemti bez API atslēgas, testa dzinēja žurnālā tiek atzīmēti kā brīdinājumi (vienu reizi katrai testa sesijai un izsaucējam), ļaujot identificēt pakalpojumus, kas vēl jāatjaunina. Tie netiek iekļauti testa sesiju žurnālos.

#### Kā pabeigt pāreju?

Kad visi testa pakalpojumi nodrošina savu API atslēgu, atspējojiet opciju **API atslēgas ir neobligātas**, lai visiem atpakaļizsaukumiem būtu nepieciešamas API atslēgas. Testa pakalpojumu atpakaļizsaukumu iestatījumus varat skatīt un pārvaldīt [sistēmas administrēšanas ekrānā](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternatīvi atpakaļizsaukumus varat pārvaldīt arī caur vides mainīgajiem, kas iestatīti `gitb-ui` komponentē, šādi:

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

Plašāka informācija par pieejamajiem vides mainīgajiem ir pieejama [ražošanas instalācijas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
