Käyttöliittymän viestintä ei toimi oikein. Tämä tarkoittaa, että `gitb-ui`-komponentti ei pysty
muodostamaan palvelinlähtöisten tapahtumien (server-sent events) yhteyksiä käyttöliittymäänsä (joka toimii käyttäjän selaimessa).

#### Mikä on vaikutus?

Kun tällaisia yhteyksiä ei voida muodostaa, testi-istunnot eivät käynnisty, kun niitä suoritetaan interaktiivisesti
käyttöliittymän kautta (testit näyttävät jumittuvan eivätkä etene). Vaikka testi-istuntoja ei voi käynnistää
interaktiivisesti, se on silti mahdollista:

* Käyttöliittymässä valitsemalla testien käynnistys **taustalla**.
* **REST-rajapinnan** kautta (jos käytössä).

#### Miten tämä korjataan?

Viestintäongelmat johtuvat tyypillisesti jostakin seuraavista:
* Väärin määritetyt **ympäristömuuttujat** Test Bedin asetuksissa sen julkisen polun osalta.
* Väärin määritetty **käänteinen välityspalvelin** tai **palomuuri** Test Bediä käyttävien käyttäjien ja `gitb-ui`-komponentin välissä.

Aloita **ympäristömuuttujista** ja varmista, että `gitb-ui`-komponentti määrittää oikein:
* Muuttuja `TESTBED_HOME_LINK`, joka määrittää täydellisen julkisen polun, josta käyttäjät käyttävät Test Bediä. Se on tällä hetkellä asetettu
  arvoon `%s`.
* Muuttuja `AUTHENTICATION_COOKIE_PATH`, joka määrittää polun, johon käyttäjien istuntoeväste yhdistetään. Se on
  tällä hetkellä asetettu arvoon `%s`.
* (Valinnainen) muuttuja `WEB_CONTEXT_ROOT`, joka määrittää `gitb-ui`-komponentin sisäisen web-kontekstijuuren. Se on
  tällä hetkellä asetettu arvoon `%s`.

Varmista näiden muuttujien osalta, että:
1. Kaikki muuttujat on asetettu odottamiisi arvoihin.
2. Muuttujan `TESTBED_HOME_LINK` loppuosa on `AUTHENTICATION_COOKIE_PATH`.
3. Jos määrität `WEB_CONTEXT_ROOT`-muuttujan ja [käytät käänteistä välityspalvelinta](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   varmista, että välityspalvelin yhdistää julkisen ja sisäisen polun oikein.
4. Näissä ominaisuuksissa ei ole ylimääräisiä loppukauttaviivoja, jotka tekisivät niistä ristiriitaisia.

Jos olet varma, että muuttujat on määritetty oikein, jäljelle jäävä syy on **väärin määritetty käänteinen välityspalvelin
tai palomuuri**. Palvelinlähtöiset tapahtumat ovat tavallisia pitkäikäisiä HTTP-vastauksia (tyyppiä `text/event-stream`), joten varmista,
että:
* Mikään välityspalvelin tai palomuuri ei estä tai katkaise pitkäikäisiä HTTP-vastauksia (tarkista välityspalvelimen luku- tai lepoaikakatkaisut,
  joiden tulee olla vähintään muutama minuutti).
* Mikään välityspalvelin ei puskuroi tai pakkaa Test Bedin vastauksia (katso suositukset välityspalvelimen puskuroinnin poistamiseksi käytöstä).
* Välityspalvelin välittää käyttäjien istuntoevästeen `gitb-ui`-komponentille.

Huomaa, että kun käyttäjät avaavat Test Bedistä useita selainvälilehtiä pelkän HTTP/1.1:n kautta, selaimet rajoittavat yhteyksien määrää
sivustoa kohti (tyypillisesti 6:een), mikä voi aiheuttaa viiveitä. **HTTP/2:n** käyttö käänteisessä välityspalvelimessa poistaa tämän rajoituksen.
Asetuksista riippuen asiaankuuluvia virheitä voi löytyä myös selaimen verkonvalvontavälilehdeltä.

Lisätietoja on [tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), erityisesti osioissa
[käyttöosoitteen määrittäminen](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[perusasetusten valmistelu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[käänteisen välityspalvelimen määrittäminen](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) ja
[palomuurin määrittäminen](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
