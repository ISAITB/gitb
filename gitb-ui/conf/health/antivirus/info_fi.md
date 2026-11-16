Virustorjuntapalvelu on tällä hetkellä **poissa käytöstä**. Tämä ei ole ongelma, koska ympäristö toimii tällä hetkellä
**kehitystilassa**. Kun palvelu on käytössä, se tarkistaa kaikki tiedostolataukset, kuten:

* Yhteisön ylläpitäjien lataamat **testisarjat**.
* Kaikkien tasojen (toimiala, organisaatio, järjestelmä, ilmoitus) **asetusominaisuudet**, jotka ovat tyyppiä `binary`.
* **Ylläpitäjien lataukset**, kuten yhteisön ja järjestelmän resurssit, merkit ja tietoarkistot.
* **Testi-istunnon syötteet** `interact`-vaiheissa, jotka ovat tiedostolatauksia.

Loppukäyttäjille avoimen Test Bed -ympäristön tulisi toimia **tuotantotilassa**. Tuotantoympäristössä virustorjuntapalvelun
käyttöönotto on erittäin suositeltavaa, vaikkakaan ei pakollista.

#### Miten palvelu otetaan käyttöön?

Virustorjuntapalvelua hallitaan ympäristömuuttujilla. Palvelun käyttöönottoa varten `gitb-ui`-komponentin asetuksia
tulee muuttaa seuraavasti (olettaen Docker Composen käyttö):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Aseta arvoksi true ottaaksesi palvelun käyttöön.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Isäntäosoite, josta gitb-ui tavoittaa virustorjuntapalvelun.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Portti, jota virustorjuntapalvelu kuuntelee.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Lisätietoja on [virustorjuntaa käsittelevässä osiossa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
