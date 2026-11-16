Az [egyedi tesztszolgáltatások](https://www.itb.ec.europa.eu/docs/services/latest/) visszahívásai **le vannak tiltva**. Ilyen visszahívásokat a tesztmunkamenetek során a következő célokra indítanának:

- A teszt-motor értesítése a függőben lévő `receive` lépések (vagy a kezelővel rendelkező `interact` lépések) befejezéséről.
- Üzenetek küldése a **tesztmunkamenet-naplóba** való felvételhez.

#### Hogyan kezelhetők a visszahívási beállítások?

A tesztszolgáltatás-visszahívási beállítások megtekintéséhez és kezeléséhez lépjen a [rendszeradminisztrációs képernyőre](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

A visszahívások a `gitb-ui` összetevőn megadott környezeti változókkal is kezelhetők az alábbiak szerint:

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

Az elérhető környezeti változókról további információ az [éles telepítési útmutatóban](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties) található.

