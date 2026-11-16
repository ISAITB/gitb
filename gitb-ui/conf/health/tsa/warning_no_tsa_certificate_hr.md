Usluga pouzdanog vremenskog žiga **omogućena** je i **radi**, ali vremenski žigovi koje pruža **ne uključuju certifikat usluge**. Istodobno je Test Bed konfiguriran tako da u PDF potpise uključuje podatke za dugoročnu validaciju (varijabla okruženja `SIGNATURE_LT_ENABLED` postavljena je na `true`).

#### Kakav je utjecaj?

Podaci za dugoročnu validaciju (certifikati i informacije o opozivu, što rezultira potpisima na razini PAdES **B-LT**) prikupljaju se i za certifikat usluge koja je izdala pouzdani vremenski žig. Budući da usluga ne pruža svoj certifikat, **za vremenski žig ne mogu se dodati nikakvi podaci za validaciju**. PDF izvješća konfigurirana s digitalnim potpisima i dalje će se generirati i potpisivati, s pouzdanim vremenskim žigom i podacima za validaciju certifikata potpisnika. Međutim, validatori koji inače ne mogu dohvatiti certifikat usluge vremenskih žigova možda neće moći provjeriti vremenski žig. Digitalni potpisi su neobavezni, pa to ni na koji način ne utječe na rad sustava Test Bed.

#### Kako to riješiti?

Zahtjevi za vremenski žig uvijek traže od usluge da uključi svoj certifikat, pa je to izbor usluge koju koristite. Trebate ili koristiti uslugu koja uključuje svoj certifikat u vremenske žigove koje izdaje ili, ako podaci za dugoročnu validaciju nisu potrebni, postaviti `SIGNATURE_LT_ENABLED` na `false`. Usluga je trenutačno konfigurirana na sljedeći način (sve postavke su varijable okruženja komponente `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekundi
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Više informacija o postavljanju potražite u
[odjeljku o vremenskim žigovima](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
