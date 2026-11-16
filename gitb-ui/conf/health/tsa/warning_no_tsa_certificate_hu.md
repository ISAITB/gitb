A megbízható időbélyeg-szolgáltatás **engedélyezve van** és **működik**, de az általa biztosított időbélyegek **nem tartalmazzák a szolgáltatás tanúsítványát**. Ugyanakkor a Test Bed úgy van beállítva, hogy a PDF-aláírásokba hosszú távú érvényesítési adatokat is tegyen (a `SIGNATURE_LT_ENABLED` környezeti változó értéke `true`).

#### Mi a hatása?

A hosszú távú érvényesítési adatok (tanúsítványok és visszavonási információk, amelyek a PAdES **B-LT** szintű aláírásokat eredményezik) a megbízható időbélyeget kibocsátó szolgáltatás tanúsítványához is gyűjtésre kerülnek. Mivel a szolgáltatás nem adja meg a tanúsítványát, **az időbélyeghez nem adhatók hozzá érvényesítési adatok**. A digitális aláírást tartalmazóra beállított PDF-jelentések továbbra is elkészülnek és alá lesznek írva, megbízható időbélyeggel és az aláírótanúsítvány érvényesítési adataival. Azonban előfordulhat, hogy azok az ellenőrzők, amelyek másként nem tudják lekérni az időbélyeg-szolgáltatás tanúsítványát, nem tudják ellenőrizni az időbélyeget. A digitális aláírások opcionálisak, így ez semmilyen módon nem befolyásolja a Test Bed működését.

#### Hogyan javítható?

Az időbélyeg-kérések mindig kérik a szolgáltatást, hogy tegye bele a tanúsítványát, így ez az Ön által használt szolgáltatás döntése. Vagy olyan szolgáltatást használjon, amely a kibocsátott időbélyegekbe belefoglalja a tanúsítványát, vagy ha a hosszú távú érvényesítési adatokra nincs szükség, állítsa a `SIGNATURE_LT_ENABLED` értékét `false`-ra. A szolgáltatás jelenlegi beállításai a következők (mindegyik a `gitb-ui` összetevő környezeti változója):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s másodperc
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

További beállítási információkért tekintse meg az [éles telepítési útmutató](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) [időbélyegekkel kapcsolatos szakaszát](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps).
