Storitev zaupanja vrednih časovnih žigov je **omogočena** in **deluje**, vendar časovni žigi, ki jih zagotavlja, **ne vključujejo potrdila storitve**. Hkrati je orodje Test Bed nastavljeno tako, da v podpise PDF vključuje podatke za dolgoročno validacijo (spremenljivka okolja `SIGNATURE_LT_ENABLED` je nastavljena na `true`).

#### Kakšen je vpliv?

Podatki za dolgoročno validacijo (potrdila in informacije o preklicu, kar povzroči podpise na ravni PAdES **B-LT**) se zbirajo tudi za potrdilo storitve, ki je izdala zaupanja vreden časovni žig. Ker storitev svojega potrdila ne zagotavlja, **za časovni žig ni mogoče dodati nobenih podatkov za validacijo**. Poročila PDF, konfigurirana z digitalnimi podpisi, bodo še vedno ustvarjena in podpisana, z zaupanja vrednim časovnim žigom in s podatki za validacijo podpisnega potrdila. Validatorji, ki potrdila storitve časovnih žigov sicer ne morejo pridobiti, pa morda ne bodo mogli preveriti časovnega žiga. Digitalni podpisi so neobvezni, zato to na noben način ne vpliva na delovanje orodja Test Bed.

#### Kako to odpraviti?

Zahtevki za časovne žige vedno zahtevajo, da storitev vključi svoje potrdilo, zato gre za izbiro storitve, ki jo uporabljate. Uporabite storitev, ki v izdane časovne žige vključuje svoje potrdilo, ali pa, če podatki za dolgoročno validacijo niso potrebni, nastavite `SIGNATURE_LT_ENABLED` na `false`. Storitev je trenutno konfigurirana na naslednji način (vse nastavitve so spremenljivke okolja komponente `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekund
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Več informacij o nastavitvi najdete v [razdelku o časovnih žigih](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
