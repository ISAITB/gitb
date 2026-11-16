A megbízható időbélyeg-szolgáltatás jelenleg **le van tiltva**, miközben a Test Bed úgy van beállítva, hogy a PDF-aláírásokba hosszú távú érvényesítési adatokat is tegyen (a `SIGNATURE_LT_ENABLED` környezeti változó értéke `true`).

#### Mi a hatása?

A hosszú távú érvényesítési adatok (tanúsítványok és visszavonási információk, amelyek a PAdES **B-LT** szintű aláírásokat eredményezik) csak megbízható időbélyeget tartalmazó aláírásokhoz adhatók hozzá. Mivel nincs engedélyezett időbélyeg-szolgáltatás, a beállított B-LT szint **nem lesz elérve**. A digitális aláírást tartalmazóra beállított PDF-jelentések továbbra is elkészülnek és alá lesznek írva, de csak az alapszintű **B-B** szinten, érvényesítési adatok nélkül. A digitális aláírások opcionálisak, így ez semmilyen módon nem befolyásolja a Test Bed működését.

#### Hogyan javítható?

Vagy engedélyezze a megbízható időbélyeg-szolgáltatást, vagy ha a hosszú távú érvényesítési adatokra nincs szükség, állítsa a `SIGNATURE_LT_ENABLED` értékét `false`-ra. A megbízható időbélyeg-szolgáltatást környezeti változókon keresztül kezelik. Az engedélyezéshez módosítsa a `gitb-ui` összetevő konfigurációját az alábbiak szerint (Docker Compose használatát feltételezve):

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
