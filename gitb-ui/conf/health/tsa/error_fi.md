Luotettu aikaleimapalvelu on käytössä mutta ei toimi oikein. Palvelun tarkistus ilmoitti seuraavan virheen:
```
%1$s
```

#### Mikä on vaikutus?

Käytössä oleva mutta toimimaton luotettu aikaleimapalvelu tarkoittaa, että sellaisten PDF-raporttien luonti, jotka on määritetty sisältämään
digitaalisia allekirjoituksia, tapahtuu ilman luotettua aikaleimaa allekirjoituksissa. Tämä tarkoittaa myös, että näihin
allekirjoituksiin ei voi lisätä pitkäaikaisen validoinnin tietoja (jos `SIGNATURE_LT_ENABLED` on asetettu). Tämä koskee:

* Vaatimustenmukaisuusraportteja ja -todistuksia.
* Testitapaus- ja testivaiheraportteja.

Vaikka ongelma jatkuu, sillä ei ole vaikutusta testien suoritukseen, muihin hallintatoimiin tai PDF-raporttien luontiin. Jokainen epäonnistunut aikaleimapyyntö kirjataan `gitb-ui`-komponentin varoitukseksi.

#### Miten tämä korjataan?

Luotettu aikaleimapalvelu on käytössä, koska ympäristömuuttujan `TSA_SERVER_ENABLED` arvo on `true`.
Nopea väliaikainen ratkaisu on asettaa arvoksi `false`, jolloin aikaleimapyynnöt poistetaan tilapäisesti käytöstä (PDF-raportit allekirjoitetaan silloin myös ilman aikaleimoja).

Täydellinen korjaus edellyttää selvittämään, miksi `gitb-ui`-komponentti ei tavoita määritettyä palvelua tai miksi palvelu ei hyväksy sen pyyntöjä.
Palvelu on tällä hetkellä määritetty seuraavasti (kaikki asetukset ovat `gitb-ui`-komponentin ympäristömuuttujia):

* `TSA_SERVER_URL`: `%2$s`. Tarkista, että osoite on oikein ja että `gitb-ui` tavoittaa sen (myös mahdollinen välityspalvelin huomioon ottaen).
* `TSA_SERVER_TIMEOUT`: %3$s sekuntia. Tämä on enimmäisaika, joka palvelua odotetaan (yhteyden muodostamiseen ja vastaukseen). Pidennä aikaa, jos palvelu vastaa hitaasti.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Jos palvelu vaatii tunnistautumisen, aseta arvoksi `true` ja anna tunnukset (HTTP-perustunnistautuminen) muuttujien `TSA_SERVER_USERNAME` ja `TSA_SERVER_PASSWORD` kautta.
* `TSA_SERVER_POLICY_OID`: %5$s. Jos palvelu vaatii tietyn aikaleimakäytännön, anna sen objektitunniste (esim. `1.2.3.4`) tässä. Muuten jätä kenttä tyhjäksi.

Lisätietoja asetuksista on [aikaleimoja käsittelevässä osiossa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
