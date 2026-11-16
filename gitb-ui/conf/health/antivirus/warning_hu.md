A vírusellenőrző szolgáltatás jelenleg **le van tiltva**. Mivel **éles módban** fut,
ez fontos, kezelendő sebezhetőségnek minősül.

#### Mi a hatása?

A letiltott vírusellenőrző szolgáltatás nem okoz hibákat, de azt jelenti, hogy a felhasználók fájlfeltöltéseit jelenleg
nem ellenőrzi. Ilyen feltöltések például:

* A közösségi adminisztrátorok **tesztcsomagjai**.
* Az összes szinten (terület, szervezet, rendszer, nyilatkozat) lévő, `binary` típusú **konfigurációs tulajdonságok**.
* Az **adminisztrátori feltöltések**, például közösségi és rendszererőforrások, jelvények és adatarchívumok.
* Az `interact` lépések **tesztmunkamenet-bemenetei**, amelyek fájlfeltöltések.

Mivel **éles módban** fut, feltételezhető, hogy a végfelhasználók hozzáférnek a Test Bed-példányhoz.
A tesztek konfigurációjától függően ki lehet téve a nem adminisztrátor felhasználók által feltöltött rosszindulatú fájloknak,
amelyek észrevétlenek maradnak.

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
