Luotettu aikaleimapalvelu on tällä hetkellä **poissa käytöstä**. Tämä ei ole ongelma, koska luotetut aikaleimat ovat täysin
valinnaisia.

Palvelun käyttöönotto lisää luotetut aikaleimat kaikkiin luotuihin PDF-raportteihin, mukaan lukien:
* Vaatimustenmukaisuusraportit ja -todistukset.
* Testitapaus- ja testivaiheraportit.

**Tuotantotilassa** luotettujen aikaleimojen sisällyttäminen (valinnaisiin) allekirjoituksiin olisi hyvä
käytäntö. Huomaa, että aikaleimat ja digitaaliset allekirjoitukset kokonaisuudessaan ovat täysin valinnaisia, eikä niiden ohittaminen vaikuta
mitenkään Test Bedin toimintaan.

#### Miten palvelu otetaan käyttöön?

Luotettua aikaleimapalvelua hallitaan ympäristömuuttujilla. Palvelun käyttöönottoa varten
`gitb-ui`-komponentin asetuksia tulee muuttaa seuraavasti (olettaen Docker Composen käyttö):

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

Vain `TSA_SERVER_ENABLED` ja `TSA_SERVER_URL` ovat pakollisia. Muut asetukset ovat valinnaisia ja tarpeen vain, jos
aikaleimapalvelusi vaatii niitä.

Lisätietoja on [aikaleimoja käsittelevässä osiossa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
