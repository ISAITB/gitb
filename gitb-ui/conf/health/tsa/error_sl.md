Storitev zaupanja vrednih časovnih žigov je omogočena, vendar ne deluje pravilno. Preverjanje storitve je javilo naslednjo napako:
```
%1$s
```

#### Kakšen je vpliv?

Omogočena, a nedelujoča storitev zaupanja vrednih časovnih žigov pomeni, da bo ustvarjanje poročil PDF, konfiguriranih za vključitev digitalnih podpisov, **neuspešno**, saj bodo podpisi nastali **brez zaupanja vrednega časovnega žiga**. To pomeni tudi, da podatkov za dolgoročno validacijo (če je nastavljeno `SIGNATURE_LT_ENABLED`) ni mogoče dodati tem podpisom. To vpliva na:

* Poročila in potrdila o skladnosti.
* Poročila o testnih primerih in korakih testa.

Dokler težava traja, ni vpliva na izvajanje testov, druga administrativna dejanja ali ustvarjanje poročil PDF.
Vsak neuspešen zahtevek za časovni žig komponenta `gitb-ui` zabeleži kot opozorilo.

#### Kako to odpraviti?

Storitev zaupanja vrednih časovnih žigov je omogočena, ker je spremenljivka okolja `TSA_SERVER_ENABLED` nastavljena na `true`.
Hitra začasna rešitev je, da jo nastavite na `false`, s čimer začasno onemogočite zahtevke za časovne žige (poročila bodo nato podpisana tudi brez časovnih žigov).

Za popolno odpravo težave pa preverite, zakaj konfigurirane storitve komponenta `gitb-ui` ne more doseči ali zakaj je ne sprejema. Storitev je trenutno konfigurirana na naslednji način (vse nastavitve so spremenljivke okolja komponente `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Preverite, ali je ta naslov pravilen in ga komponenta `gitb-ui` lahko doseže (upoštevajte morebitni posredniški strežnik).
* `TSA_SERVER_TIMEOUT`: %3$s sekund. To je največji čas, ki ga čakamo na storitev (na povezavo in odgovor). Povečajte ga, če se storitev odziva počasi.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Če storitev zahteva overjanje, nastavite to na `true` in podajte poverilnice (HTTP basic overjanje) prek `TSA_SERVER_USERNAME` in `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Če storitev zahteva določeno politiko časovnih žigov, tukaj nastavite njen identifikator objekta (npr. `1.2.3.4`). Sicer pustite prazno.

Več informacij o nastavitvi najdete v [razdelku o časovnih žigih](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
