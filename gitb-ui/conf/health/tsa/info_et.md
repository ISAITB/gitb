Usaldusväärne ajatempliteenus on praegu **keelatud**. See ei ole probleem, kuna usaldusväärsed ajatemplid on täiesti 
valikulised.

Teenuse lubamine lisab usaldusväärsed ajatemplid kõigile koostatud PDF-aruannetele, sealhulgas:
* Vastavusaruanded ja -sertifikaadid.
* Testjuhtumi ja testisammu aruanded.

**Tootmisrežiimis** töötades oleks usaldusväärsete ajatemplite lisamine (valikuliste) allkirjade osana hea
tava. Pange tähele, et ajatemplid ja digitaalallkirjad tervikuna on täiesti valikulised ning nende vahelejätmine ei mõjuta
Test Bedi toimimist mingil moel.

#### Kuidas teenust lubada?

Usaldusväärset ajatempliteenust hallatakse keskkonnamuutujate kaudu. Teenuse lubamiseks tuleks komponendi `gitb-ui`
seadistust kohandada järgmiselt (eeldades Docker Compose'i kasutamist):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Teenuse lubamiseks määrake väärtuseks true.
     - TSA_SERVER_ENABLED = true
     # Hostiaadress, mille kaudu gitb-ui saab ajatempliteenusele ligi.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Valikuline: maksimaalne aeg (sekundites) ajatempliteenuse ootamiseks (vaikimisi 30).
     - TSA_SERVER_TIMEOUT = 30
     # Valikuline: määrake väärtuseks true, kui ajatempliteenus nõuab autentimist (HTTP-põhiautentimine).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Valikuline: soovitava ajatempli poliitika objektitunnus, kui teenus nõuab kindlat poliitikat.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Kohustuslikud on ainult `TSA_SERVER_ENABLED` ja `TSA_SERVER_URL`. Ülejäänud seaded on valikulised ja neid on vaja ainult siis, kui teie
ajatempliteenus neid nõuab.

Lisateavet leiate [ajatemplitega seotud jaotisest](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[tootmispaigalduse juhendis](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
