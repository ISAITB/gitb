Storitev zaupanja vrednih časovnih žigov je trenutno **onemogočena**. To ni težava, saj so zaupanja vredni časovni žigi popolnoma neobvezni.

Z omogočitvijo storitve bodo zaupanja vredni časovni žigi vključeni v vsa ustvarjena poročila PDF, vključno z:
* Poročili in potrdili o skladnosti.
* Poročili o testnih primerih in korakih testa.

Pri delovanju v **produkcijskem načinu** je vključitev zaupanja vrednih časovnih žigov v vaše (neobvezne) podpise dobra praksa. Upoštevajte, da so časovni žigi in digitalni podpisi kot celota povsem neobvezni, njihova opustitev pa na noben način ne vpliva na delovanje orodja Test Bed.

#### Kako omogočiti storitev?

Storitev zaupanja vrednih časovnih žigov se upravlja prek spremenljivk okolja. Za omogočitev storitve prilagodite konfiguracijo komponente `gitb-ui` na naslednji način (ob predpostavki uporabe Docker Compose):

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
