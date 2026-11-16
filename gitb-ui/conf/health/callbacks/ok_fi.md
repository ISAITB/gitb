Testimoottorin takaisinkutsut näyttävät **toimivan oikein**. Tämä tarkoittaa, että ulkoisten testikomponenttien ja
testattavien järjestelmien tulisi pystyä kutsumaan `gitb-srv`-testimoottoria.

Testimoottorin takaisinkutsuja käytetään kahdessa tapauksessa:
* Kun testitapaukset **vastaanottavat viestejä** testattavilta järjestelmiltä.
* Kun käytetään [mukautettuja laajennuspalveluja](https://www.itb.ec.europa.eu/docs/services/latest/), jotka tuottavat syötettä
  **testi-istuntojen lokeihin**.

Tästä vastaavat testimoottorin päätepisteet kuuntelevat `CALLBACK_ROOT_URL`-osoitteen alla, joka on määritetty
`gitb-srv`-komponentin muuttujana (olettaen Docker Composen käyttö):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Kaikkien testimoottorin takaisinkutsupäätepisteiden juuri-URL.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Tällä hetkellä määritetty `CALLBACK_ROOT_URL` on `%s`.

Jos odotat edellä kuvattuja kutsuja testimoottoriin, varmista, että tämä URL-osoite on määritetty oikein. Huomaa, että
testimoottorin tulee olla julkisesti tai paikallisesti saavutettavissa testitapaustesi ja sen mukaan, miten tukevat testipalvelut käyttävät
testimoottoria. Lisätietoja on [käyttöosoitetta käsittelevässä osiossa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
[tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
