A megbízható időbélyeg-szolgáltatás jelenleg **le van tiltva**. Ez nem probléma, mivel a megbízható időbélyegek teljesen opcionálisak.

A szolgáltatás engedélyezése megbízható időbélyegeket fog hozzáadni minden előállított PDF-jelentéshez, többek között:
* A megfelelőségi jelentésekhez és tanúsítványokhoz.
* A tesztesetek és tesztlépések jelentéseihez.

**Éles módban** futtatva jó gyakorlat lenne a megbízható időbélyegeket az (opcionális) aláírások részeként alkalmazni. Megjegyzendő, hogy az időbélyegek és a digitális aláírások egésze teljesen opcionális, és kihagyásuk semmilyen módon nem befolyásolja a Test Bed működését.

#### Hogyan engedélyezhető a szolgáltatás?

A megbízható időbélyeg-szolgáltatást környezeti változókon keresztül kezelik. A szolgáltatás engedélyezéséhez módosítsa a `gitb-ui` összetevő konfigurációját az alábbiak szerint (Docker Compose használatát feltételezve):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Állítsa true értékre a szolgáltatás engedélyezéséhez.
     - TSA_SERVER_ENABLED = true
     # A gazdagép címe, amelyen a gitb-ui elérheti az időbélyeg-szolgáltatást.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Opcionális: a várakozás maximális ideje másodpercben az időbélyeg-szolgáltatásra (alapértelmezett 30).
     - TSA_SERVER_TIMEOUT = 30
     # Opcionális: állítsa true értékre, ha az időbélyeg-szolgáltatás hitelesítést igényel (HTTP alapvető hitelesítés).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Opcionális: a kért időbélyeg-szabályzat objektumazonosítója, ha a szolgáltatás meghatározottat igényel.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Csak a `TSA_SERVER_ENABLED` és a `TSA_SERVER_URL` kötelező. A többi beállítás opcionális, és csak akkor szükséges, ha az időbélyeg-szolgáltatás megköveteli őket.

További információ az [éles telepítési útmutató](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) [időbélyegekkel kapcsolatos szakaszában](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) található.
