Luotettu aikaleimapalvelu on tällä hetkellä **poissa käytöstä**, mutta Test Bed on määritetty sisällyttämään PDF-allekirjoituksiin pitkän aikavälin validointitiedot (ympäristömuuttujan `SIGNATURE_LT_ENABLED` arvo on `true`).

#### Mikä on vaikutus?

Pitkän aikavälin validointitiedot (varmenteet ja peruutustiedot, jotka tuottavat PAdES-tason **B-LT** mukaisia allekirjoituksia) voidaan lisätä vain allekirjoituksiin, jotka sisältävät luotetun aikaleiman. Koska aikaleimapalvelua ei ole käytössä, määritettyä tasoa B-LT **ei saavuteta**. Digitaalisia allekirjoituksia sisältävät PDF-raportit luodaan ja allekirjoitetaan edelleen, mutta vain perustasolla **B-B** ja ilman validointitietoja. Digitaaliset allekirjoitukset ovat valinnaisia, joten tämä ei vaikuta millään tavalla Test Bedin toimintaan.

#### Miten tämä korjataan?

Ota luotettu aikaleimapalvelu käyttöön tai, jos pitkän aikavälin validointitietoja ei tarvita, aseta `SIGNATURE_LT_ENABLED` arvoon `false`. Luotettua aikaleimapalvelua hallitaan ympäristömuuttujilla. Ota se käyttöön muuttamalla `gitb-ui`-komponentin asetuksia seuraavasti (olettaen Docker Composen käyttö):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Aseta arvoksi true ottaaksesi palvelun käyttöön.
     - TSA_SERVER_ENABLED = true
     # Isäntäosoite, josta gitb-ui tavoittaa aikaleimapalvelun.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Valinnainen: enimmäisaika (sekunteina), jonka aikaleimapalvelua odotetaan (oletus 30).
     - TSA_SERVER_TIMEOUT = 30
     # Valinnainen: aseta arvoksi true, jos aikaleimapalvelu vaatii tunnistautumisen (HTTP-perustunnistautuminen).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Valinnainen: pyydettävän aikaleimakäytännön objektitunniste, jos palvelu vaatii tietyn käytännön.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Vain `TSA_SERVER_ENABLED` ja `TSA_SERVER_URL` ovat pakollisia. Muut asetukset ovat valinnaisia ja tarpeen vain, jos aikaleimapalvelu vaatii ne.

Lisätietoja on [aikaleimoja käsittelevässä osiossa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
