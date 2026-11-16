Virustorjuntapalvelu on käytössä mutta ei toimi oikein. Palvelun tarkistus ilmoitti seuraavan virheen:
```
%s
```

#### Mikä on vaikutus?

Käytössä oleva mutta toimimaton virustorjuntapalvelu aiheuttaa sen, että kaikki käyttäjien tekemät tiedostolataukset **epäonnistuvat**. Tällaisia latauksia ovat:
* Yhteisön ylläpitäjien lataamat **testisarjat**.
* Kaikkien tasojen (toimiala, organisaatio, järjestelmä, ilmoitus) **asetusominaisuudet**, jotka ovat tyyppiä `binary`.
* **Ylläpitäjien lataukset**, kuten yhteisön ja järjestelmän resurssit, merkit ja tietoarkistot.
* **Testi-istunnon syötteet** `interact`-vaiheissa, jotka ovat tiedostolatauksia.

Toiminnot, jotka eivät sisällä tiedostolatauksia, toimivat edelleen. Myös sellaisten testi-istuntojen suoritus, jotka eivät
pyydä käyttäjiltä latauksia, toimii.

#### Miten tämä korjataan?

Virustorjuntapalvelu on käytössä, koska ympäristömuuttujan `ANTIVIRUS_SERVER_ENABLED` arvo on `true`.
Nopea väliaikainen ratkaisu on asettaa arvoksi `false`, jolloin virustarkistukset poistetaan tilapäisesti käytöstä.

Täydellinen korjaus edellyttää selvittämään, miksi määritetty palvelu on poissa verkosta tai miksi `gitb-ui`-komponentti
ei tavoita sitä. Nykyiset asetukset (ympäristömuuttujien kautta määritetyt) ovat seuraavat:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Varmista, että virustorjuntapalvelu on käynnissä ja `gitb-ui` tavoittaa sen annettujen ympäristömuuttujien perusteella.
Katso myös [virustorjuntaa käsittelevä osio](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[tuotantoasennuksen oppaasta](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
