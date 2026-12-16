Usaldusväärne ajatempliteenus on lubatud, kuid ei tööta õigesti. Teenuse kontroll teatas järgmisest veast:
```
%1$s
```

#### Milline on mõju?

Lubatud, kuid mittetoimiv usaldusväärne ajatempliteenus tähendab, et digitaalallkirju sisaldama seadistatud PDF-aruanded
koostatakse **ilma usaldusväärse ajatemplita** nende allkirjades. See tähendab ka seda, et nendele allkirjadele ei saa
lisada pikaajalise valideerimise andmeid (kui `SIGNATURE_LT_ENABLED` on seatud). See puudutab:

* Vastavusaruandeid ja -sertifikaate.
* Testjuhtumi ja testisammu aruandeid.

Kuni probleem püsib, ei mõjuta see testide täitmist, muid haldustoiminguid ega PDF-aruannete koostamist. Iga ebaõnnestunud ajatemplipäring logitakse komponendi `gitb-ui` poolt hoiatusena.

#### Kuidas seda lahendada?

Usaldusväärne ajatempliteenus on lubatud, kuna keskkonnamuutuja `TSA_SERVER_ENABLED` on seatud väärtusele `true`.
Kiire lahendus on seada see väärtusele `false`, et ajatemplipäringud ajutiselt välja lülitada (aruandeid allkirjastatakse siis ka ilma ajatemplita).

Täielikuks lahendamiseks tuleks aga uurida, miks seadistatud teenus on komponendile `gitb-ui` kättesaamatu või miks see ei aktsepteeri selle päringuid.
Teenus on praegu seadistatud järgmiselt (kõik seaded on komponendi `gitb-ui` keskkonnamuutujad):

* `TSA_SERVER_URL`: `%2$s`. Kontrollige, et aadress on õige ja et `gitb-ui` saab sellele ligi (sh arvestades võimalikku puhverserverit).
* `TSA_SERVER_TIMEOUT`: %3$s sekundit. See on maksimaalne aeg teenuse ootamiseks (ühenduse loomiseks ja vastuse saamiseks). Suurendage seda, kui teenus vastab aeglaselt.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Kui teenus nõuab autentimist, seadke väärtuseks `true` ning esitage volitused (HTTP-põhiautentimine) muutujate `TSA_SERVER_USERNAME` ja `TSA_SERVER_PASSWORD` kaudu.
* `TSA_SERVER_POLICY_OID`: %5$s. Kui teenus nõuab kindlat ajatempli poliitikat, lisage selle objektitunnus (nt `1.2.3.4`) siia. Vastasel juhul jätke väli tühjaks.

Lisateavet seadistamise kohta leiate ka [ajatemplitega seotud jaotisest](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[tootmispaigalduse juhendis](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
