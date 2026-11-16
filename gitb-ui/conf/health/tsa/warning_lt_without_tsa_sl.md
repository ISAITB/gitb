Storitev zaupanja vrednih časovnih žigov je trenutno **onemogočena**, vendar je orodje Test Bed nastavljeno tako, da v podpise PDF vključuje podatke za dolgoročno validacijo (spremenljivka okolja `SIGNATURE_LT_ENABLED` je nastavljena na `true`).

#### Kakšen je vpliv?

Podatke za dolgoročno validacijo (potrdila in informacije o preklicu, kar povzroči podpise na ravni PAdES **B-LT**) je mogoče dodati le podpisom, ki vključujejo zaupanja vreden časovni žig. Ker ni omogočena nobena storitev časovnih žigov, nastavljena raven B-LT **ne bo dosežena**. Poročila PDF, konfigurirana z digitalnimi podpisi, bodo še vedno ustvarjena in podpisana, vendar le na osnovni ravni **B-B** in brez kakršnihkoli podatkov za validacijo. Digitalni podpisi so neobvezni, zato to na noben način ne vpliva na delovanje orodja Test Bed.

#### Kako to odpraviti?

Omogočite storitev zaupanja vrednih časovnih žigov ali, če podatki za dolgoročno validacijo niso potrebni, nastavite `SIGNATURE_LT_ENABLED` na `false`. Storitev zaupanja vrednih časovnih žigov se upravlja prek spremenljivk okolja. Za njeno omogočitev prilagodite konfiguracijo komponente `gitb-ui` na naslednji način (ob predpostavki uporabe Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nastavite na true za omogočitev storitve.
     - TSA_SERVER_ENABLED = true
     # Naslov gostitelja, na katerem je storitev časovnih žigov dosegljiva za gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Neobvezno: največji čas (v sekundah) čakanja na storitev časovnih žigov (privzeto 30).
     - TSA_SERVER_TIMEOUT = 30
     # Neobvezno: nastavite na true, če storitev zahteva overjanje (HTTP basic overjanje).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Neobvezno: identifikator objekta politike časovnih žigov, ki jo želite zahtevati, če storitev zahteva določeno.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Obvezni sta le `TSA_SERVER_ENABLED` in `TSA_SERVER_URL`. Preostale nastavitve so neobvezne in potrebne le, če jih vaša storitev časovnih žigov zahteva.

Več informacij je na voljo v [razdelku o časovnih žigih](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
