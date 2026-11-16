A vírusellenőrző szolgáltatás jelenleg **le van tiltva**. Ez nem számít problémának, mivel jelenleg
**fejlesztői módban** fut. Engedélyezéskor a szolgáltatás minden fájlfeltöltést ellenőriz, például:

* A közösségi adminisztrátorok **tesztcsomagjait**.
* Az összes szinten (terület, szervezet, rendszer, nyilatkozat) lévő, `binary` típusú **konfigurációs tulajdonságokat**.
* Az **adminisztrátori feltöltéseket**, például közösségi és rendszererőforrásokat, jelvényeket és adatarchívumokat.
* Az `interact` lépések **tesztmunkamenet-bemeneteit**, amelyek fájlfeltöltések.

A végfelhasználók számára elérhető Test Bed-példányt **éles módban** kell üzemeltetni. Éles példány esetén
a vírusellenőrző szolgáltatás engedélyezése erősen ajánlott, bár nem kötelező.

#### Hogyan engedélyezhető a szolgáltatás?

A vírusellenőrző szolgáltatást környezeti változók kezelik. A szolgáltatás engedélyezéséhez a `gitb-ui` összetevő konfigurációját
az alábbiak szerint kell módosítani (Docker Compose használatát feltételezve):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Állítsa true értékre a szolgáltatás engedélyezéséhez.
     - ANTIVIRUS_SERVER_ENABLED = true
     # A gazdagép címe, amelyen a gitb-ui elérheti a vírusellenőrző szolgáltatást.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # A port, amelyen a vírusellenőrző szolgáltatás figyel.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

További információ az [éles telepítési útmutató](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/)
[vírusellenőrzéssel kapcsolatos szakaszában](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning) található.
