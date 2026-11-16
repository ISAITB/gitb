A vírusellenőrző szolgáltatás engedélyezve van, de nem működik megfelelően. A szolgáltatás ellenőrzése a következő hibát jelentette:
```
%s
```

#### Mi a hatása?

Az engedélyezett, de nem működő vírusellenőrző szolgáltatás miatt a felhasználók minden fájlfeltöltése **sikertelen lesz**. Ilyen feltöltések például:
* A közösségi adminisztrátorok **tesztcsomagjai**.
* Az összes szinten (terület, szervezet, rendszer, nyilatkozat) lévő, `binary` típusú **konfigurációs tulajdonságok**.
* Az **adminisztrátori feltöltések**, például közösségi és rendszererőforrások, jelvények és adatarchívumok.
* Az `interact` lépések **tesztmunkamenet-bemenetei**, amelyek fájlfeltöltések.

A fájlfeltöltést nem igénylő műveletek továbbra is működnek. Azok a tesztmunkamenetek is működnek, amelyek nem kérnek
felhasználói feltöltést.

#### Hogyan javítható?

A vírusellenőrző szolgáltatás azért van engedélyezve, mert az `ANTIVIRUS_SERVER_ENABLED` környezeti változó értéke `true`.
Gyors megoldásként ezt `false` értékre állíthatja a vírusellenőrzések ideiglenes kikapcsolásához.

A teljes megoldáshoz azonban ki kell vizsgálnia, miért nem érhető el vagy nem elérhető a beállított szolgáltatás
a `gitb-ui` összetevő számára. A jelenlegi konfiguráció (környezeti változókkal meghatározva) a következő:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Győződjön meg arról, hogy a vírusellenőrző szolgáltatás fut, és a megadott környezeti változók alapján elérhető a `gitb-ui` számára.
Tekintse meg a [vírusellenőrzéssel kapcsolatos szakaszt](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
is az [éles telepítési útmutatóban](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
