Usaldusväärne ajatempliteenus on **lubatud** ja **töötab**, kuid selle väljastatud ajatemplid **ei sisalda teenuse sertifikaati**. Samal ajal on Test Bed seadistatud lisama PDF-allkirjadesse pikaajalise valideerimise andmed (keskkonnamuutuja `SIGNATURE_LT_ENABLED` on seatud väärtusele `true`).

#### Milline on mõju?

Pikaajalise valideerimise andmeid (sertifikaate ja tühistamisteavet, mille tulemusel tekivad PAdES-i baasprofiili **B-LT** tasemega allkirjad) kogutakse ka selle teenuse sertifikaadi kohta, mis usaldusväärse ajatempli väljastas. Kuna teenus ei paku oma sertifikaati, **ei saa ajatemplile valideerimisandmeid lisada**. Digitaalallkirju sisaldama seadistatud PDF-aruanded luuakse ja allkirjastatakse endiselt, ajatempliga ja allkirjastamissertifikaadi valideerimisandmetega. Valideerijad, kes ei saa ajatempliteenuse sertifikaati muul viisil alla laadida, ei pruugi aga ajatemplit kontrollida. Digitaalallkirjad on valikulised, seega see ei mõjuta Test Bedi toimimist mingil moel.

#### Kuidas seda lahendada?

Ajatemplipäringud paluvad teenusel alati oma sertifikaati lisada, seega on see kasutatava teenuse valik. Võite kas kasutada teenust, mis lisab oma sertifikaadi väljastatud ajatemplitesse, või, kui pikaajalise valideerimise andmeid ei vajata, seada `SIGNATURE_LT_ENABLED` väärtuseks `false`. Teenus on praegu seadistatud järgmiselt (kõik seaded on komponendi `gitb-ui` keskkonnamuutujad):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekundit
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Lisateavet seadistamise kohta leiate [ajatemplitega seotud jaotisest](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[tootmispaigalduse juhendis](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
