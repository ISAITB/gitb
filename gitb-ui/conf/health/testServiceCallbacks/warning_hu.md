Az [egyedi tesztszolgáltatások](https://www.itb.ec.europa.eu/docs/services/latest/) visszahívásai **engedélyezve vannak**, de érvényes **API-kulcsok** megadását nem igénylik. Ilyen visszahívásokat a tesztmunkamenetek során a következő célokra indítanak:

- A teszt-motor értesítése a függőben lévő `receive` lépések (vagy a kezelővel rendelkező `interact` lépések) befejezéséről.
- Üzenetek küldése a **tesztmunkamenet-naplóba** való felvételhez.

A jelenlegi konfiguráció azt jelenti, hogy:

- A REST-visszahívások: %s.
- A SOAP-visszahívások: %s.
- A tesztszolgáltatásoknak nem kell érvényes API-kulcsot megadniuk a visszahívásokhoz.

Mivel **éles módban** fut, ez kezelendő lehetséges sebezhetőségnek minősül.

#### Mi a hatása?

Ha a tesztszolgáltatás-visszahívási API-k engedélyezettek, de API-kulcsok nem szükségesek, egy külső szolgáltatás bármely aktív tesztmunkamenethez küldhet értesítést, amennyiben ismeri a tesztmunkamenet azonosítóját. Emellett, még ha konkrét tesztmunkamenetek nem is érintettek, a teszt-motor a visszahívási API-in beérkező kéréseket az elutasítás előtt feldolgozza, ami szükségtelen erőforrás-felhasználáshoz vezet.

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

