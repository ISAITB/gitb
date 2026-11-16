Kasutajaliidese side ei tööta õigesti. See tähendab, et komponent `gitb-ui` ei suuda luua oma esiotsaga
(mis töötab kasutaja brauseris) serveri saadetavate sündmuste ühendusi.

#### Milline on mõju?

Kui selliseid ühendusi ei saa luua, ei saa testsessioonid käivituda, kui neid täidetakse interaktiivselt kasutajaliidese
kaudu (testid näivad hanguvat ega edene kunagi). Pange tähele, et kuigi testsessioone ei saa interaktiivselt käivitada,
on neid siiski võimalik käivitada:

* Kasutajaliidese kaudu, valides testide käivitamise **taustal**.
* **REST API** kaudu (kui see on lubatud).

#### Kuidas seda lahendada?

Sideprobleemid tulenevad tavaliselt kas:
* Test Bedi seadistuse valesti seadistatud **keskkonnamuutujatest**, mis puudutavad selle avalikku tee avaldamist.
* Valesti seadistatud **pöördvahendajast** või **tulemüürist**, mis asub Test Bedile juurdepääsevate kasutajate ja komponendi `gitb-ui` vahel.

Alustades **keskkonnamuutujatest**, peate veenduma, et komponent `gitb-ui` määratleb õigesti:
* Muutuja `TESTBED_HOME_LINK`, mis määrab täieliku avaliku tee, mille kaudu kasutajad Test Bedile juurde pääsevad. See on praegu seatud 
  väärtusele `%s`.
* Muutuja `AUTHENTICATION_COOKIE_PATH`, mis määrab tee, millele kasutajate sessiooniküpsis seotakse. See on 
  praegu seatud väärtusele `%s`.
* (Valikuline) muutuja `WEB_CONTEXT_ROOT`, mis määrab komponendi `gitb-ui` sisemise veebikontekstijuure. See on
  praegu seatud väärtusele `%s`.

Veenduge nende muutujate puhul, et:
1. Kõik muutujad on seatud oodatud väärtustele.
2. Muutuja `TESTBED_HOME_LINK` lõpeb väärtusega `AUTHENTICATION_COOKIE_PATH`.
3. Kui määrate `WEB_CONTEXT_ROOT` ja [kasutate pöördvahendajat](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   veenduge, et vahendaja seostab avaliku ja sisemise tee õigesti.
4. Üheski neist omadustest pole liigseid lõpus olevaid kaldkriipse, mis muudaksid need ebaühtlaseks.

Kui olete kindel, et need muutujad on õigesti seadistatud, on järelejäänud põhjus **valesti seadistatud pöördvahendaja
või tulemüür**. Serveri saadetavad sündmused on tavalised pikaealised HTTP-vastused (tüüpi `text/event-stream`), seega peate tagama,
et:
* Ükski vahendaja ega tulemüür ei blokeeri ega katkesta pikaealisi HTTP-vastuseid (kontrollige vahendaja lugemis- või jõudeoleku
  ajalõppe, mis peaksid olema seatud vähemalt mõnele minutile).
* Ükski vahendaja ei puhverda ega paki Test Bedi vastuseid (vt soovitusi vahendaja puhverdamise keelamiseks).
* Vahendaja edastab kasutajate sessiooniküpsise komponendile `gitb-ui`.

Pange tähele, et kui kasutajad avavad Test Bedi mitu brauseriakent tavalise HTTP/1.1 kaudu, piiravad brauserid ühenduste arvu
saidi kohta (tavaliselt 6-ni), mis võib põhjustada viivitusi. **HTTP/2** kasutamine pöördvahendajas väldib seda piirangut.
Olenevalt seadistusest leiate asjakohaseid vigu ka oma brauseri võrgujälgimise vahekaardilt.

Lisateavet leiate [tootmispaigalduse juhendist](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), eriti jaotistest
[juurdepääsu URL-i määramine](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[põhiseadistuse ettevalmistamine](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[pöördvahendaja seadistamine](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) ja 
[tulemüüri seadistamine](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
