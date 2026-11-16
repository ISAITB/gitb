Usaldusväärne ajatempliteenus on praegu **keelatud**, kuid Test Bed on seadistatud lisama PDF-allkirjadesse pikaajalise valideerimise andmed (keskkonnamuutuja `SIGNATURE_LT_ENABLED` on seatud väärtusele `true`).

#### Milline on mõju?

Pikaajalise valideerimise andmeid (sertifikaate ja tühistamisteavet, mille tulemusel tekivad PAdES-i baasprofiili **B-LT** tasemega allkirjad) saab lisada ainult allkirjadele, millel on usaldusväärne ajatempel. Kuna ajatempliteenus ei ole lubatud, **seadistatud B-LT taset ei saavutata**. Digitaalallkirju sisaldama seadistatud PDF-aruanded luuakse ja allkirjastatakse endiselt, kuid ainult põhitasemel **B-B** ja ilma valideerimisandmeteta. Digitaalallkirjad on valikulised, seega see ei mõjuta Test Bedi toimimist mingil moel.

#### Kuidas seda lahendada?

Võite kas lubada usaldusväärse ajatempliteenuse või, kui pikaajalise valideerimise andmeid ei vajata, seada `SIGNATURE_LT_ENABLED` väärtuseks `false`. Usaldusväärset ajatempliteenust hallatakse keskkonnamuutujate kaudu. Selle lubamiseks tuleks komponendi `gitb-ui` seadistust kohandada järgmiselt (eeldades Docker Compose'i kasutamist):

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
     # Valikuline: maksimaalne aeg sekundites, mille jooksul ajatempliteenust oodata (vaikimisi 30).
     - TSA_SERVER_TIMEOUT = 30
     # Valikuline: määrake väärtuseks true, kui ajatempliteenus nõuab autentimist (HTTP-põhiautentimine).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Valikuline: taotletava ajatemplipoliitika objektitunnus, kui teenus nõuab kindlat poliitikat.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Ainult `TSA_SERVER_ENABLED` ja `TSA_SERVER_URL` on kohustuslikud. Ülejäänud seaded on valikulised ja vajalikud ainult siis, kui teie ajatempliteenus neid nõuab.

Lisateavet leiate [ajatemplitega seotud jaotisest](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[tootmispaigalduse juhendis](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
