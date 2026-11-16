Storitev protivirusnega pregledovanja je omogočena, vendar ne deluje pravilno. Preverjanje storitve je javilo naslednjo napako:
```
%s
```

#### Kakšen je vpliv?

Omogočena, a nedelujoča protivirusna storitev povzroči, da **bo nalaganje datotek** s strani uporabnikov **spodletelo**. Takšna nalaganja vključujejo:
* **Nabore testov** skrbnikov skupnosti.
* **Konfiguracijske lastnosti** na vseh ravneh (domena, organizacija, sistem, izjava) vrste `binary`.
* **Nalaganja skrbnikov**, kot so viri skupnosti in sistema, značke in arhivi podatkov.
* **Vnose testnih sej** za korake `interact`, ki so nalaganja datotek. 

Dejanja, ki ne vključujejo nalaganja datotek, bodo še naprej delovala. Upoštevajte tudi, da bo delovalo tudi izvajanje testnih sej,
ki ne zahtevajo nalaganja s strani uporabnikov.

#### Kako to odpraviti?

Protivirusna storitev je omogočena, ker je spremenljivka okolja `ANTIVIRUS_SERVER_ENABLED` nastavljena na `true`.
Hitra začasna rešitev je, da jo nastavite na `false`, s čimer protivirusno pregledovanje začasno deaktivirate.

Za popolno odpravo težave pa preverite, zakaj konfigurirana storitev ni na voljo ali je komponenta `gitb-ui`
ne more doseči. Trenutna konfiguracija (določena prek spremenljivk okolja) je naslednja:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Prepričajte se, da protivirusna storitev deluje in je komponenti `gitb-ui` dosegljiva glede na navedene spremenljivke
okolja. Oglejte si lahko tudi [razdelek o protivirusnem pregledovanju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
