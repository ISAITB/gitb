A megbízható időbélyeg-szolgáltatás engedélyezve van, de nem működik megfelelően. A szolgáltatás ellenőrzése a következő hibát jelezte:
```
%1$s
```

#### Mi a hatása?

Egy engedélyezett, de nem működő megbízható időbélyeg-szolgáltatás azt jelenti, hogy a digitális aláírást tartalmazóra beállított PDF-jelentések **megbízható időbélyeg nélkül** készülnek el az aláírásaikban. Ez azt is jelenti, hogy hosszú távú érvényesítési adatok (ha a `SIGNATURE_LT_ENABLED` be van állítva) nem adhatók hozzá ezekhez az aláírásokhoz. Ez érinti:

* A megfelelőségi jelentéseket és tanúsítványokat.
* A tesztesetek és tesztlépések jelentéseit.

Amíg a probléma fennáll, a tesztek végrehajtására, az egyéb adminisztratív műveletekre és a PDF-jelentések létrehozására nincs hatással. Minden sikertelen időbélyeg-kérést a `gitb-ui` összetevő figyelmeztetésként naplóz.

#### Hogyan javítható?

A megbízható időbélyeg-szolgáltatás azért van engedélyezve, mert a `TSA_SERVER_ENABLED` környezeti változó értéke `true`. Gyors megoldásként ezt `false` értékre állíthatja, így az időbélyeg-kérések ideiglenesen kikapcsolhatók (a jelentések ekkor időbélyegek nélkül lesznek aláírva).

A teljes megoldáshoz azonban ki kell vizsgálnia, miért nem éri el a `gitb-ui` összetevő a beállított szolgáltatást, vagy miért nem fogadja el a kéréseit. A szolgáltatás jelenlegi beállításai a következők (mindegyik a `gitb-ui` összetevő környezeti változója):

* `TSA_SERVER_URL`: `%2$s`. Ellenőrizze, hogy a cím helyes-e, és a `gitb-ui` elérheti-e (figyelembe véve az esetleges proxyt).
* `TSA_SERVER_TIMEOUT`: %3$s másodperc. Ez a szolgáltatásra (a kapcsolódásra és a válaszra) való várakozás maximális ideje. Növelje meg, ha a szolgáltatás lassan válaszol.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Ha a szolgáltatás hitelesítést igényel, állítsa `true` értékre, és adja meg a hitelesítő adatokat (HTTP alapvető hitelesítés) a `TSA_SERVER_USERNAME` és a `TSA_SERVER_PASSWORD` változókon keresztül.
* `TSA_SERVER_POLICY_OID`: %5$s. Ha a szolgáltatás meghatározott időbélyeg-szabályzatot igényel, itt adja meg annak objektumazonosítóját (pl. `1.2.3.4`). Ellenkező esetben hagyja üresen.

A további beállítási információkért tekintse meg az [éles telepítési útmutató](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) [időbélyegekkel kapcsolatos szakaszát](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps).
