Virustorjuntapalvelu on tällä hetkellä **poissa käytöstä**. Koska ympäristö toimii **tuotantotilassa**,
tätä pidetään merkittävänä haavoittuvuutena, joka tulee korjata.

#### Mikä on vaikutus?

Käytöstä poistettu virustorjuntapalvelu ei aiheuta virheitä, mutta se tarkoittaa, ettei käyttäjien tiedostolatauksia
tällä hetkellä tarkisteta. Tällaisia latauksia ovat:

* Yhteisön ylläpitäjien lataamat **testisarjat**.
* Kaikkien tasojen (toimiala, organisaatio, järjestelmä, ilmoitus) **asetusominaisuudet**, jotka ovat tyyppiä `binary`.
* **Ylläpitäjien lataukset**, kuten yhteisön ja järjestelmän resurssit, merkit ja tietoarkistot.
* **Testi-istunnon syötteet** `interact`-vaiheissa, jotka ovat tiedostolatauksia.

Koska ympäristö toimii **tuotantotilassa**, oletetaan, että loppukäyttäjät käyttävät Test Bed -ympäristöäsi.
Testiesi asetuksista riippuen ympäristö voi olla altis muiden kuin ylläpitäjäkäyttäjien lataamille haitallisille
tiedostoille, joita ei havaita.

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
