Usluga pouzdanog vremenskog žiga trenutačno je **onemogućena**. To nije problem jer su pouzdani vremenski žigovi potpuno
neobavezni.

Omogućavanjem usluge u sva generirana PDF izvješća uključit će se pouzdani vremenski žigovi, uključujući:
* Izvješća i potvrde o sukladnosti.
* Izvješća o testnim slučajevima i koracima testa.

Pri radu u **produkcijskom načinu** uključivanje pouzdanih vremenskih žigova u (neobavezne) potpise bilo bi dobra
praksa. Napominjemo da su vremenski žigovi, i digitalni potpisi u cjelini, potpuno neobavezni, a njihovo izostavljanje ni na koji
način neće utjecati na rad sustava Test Bed.

#### Kako omogućiti uslugu?

Uslugom pouzdanog vremenskog žiga upravlja se putem varijabli okruženja. Za omogućavanje usluge trebate prilagoditi
konfiguraciju komponente `gitb-ui` na sljedeći način (uz pretpostavku korištenja alata Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Postavite na true za omogućivanje usluge.
     - TSA_SERVER_ENABLED = true
     # Adresa poslužitelja na kojoj gitb-ui može doseći uslugu vremenskog žiga.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Neobavezno: maksimalno vrijeme (u sekundama) čekanja na uslugu vremenskog žiga (zadano 30).
     - TSA_SERVER_TIMEOUT = 30
     # Neobavezno: postavite na true ako usluga zahtijeva autentifikaciju (HTTP basic autentifikacija).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Neobavezno: identifikator objekta politike vremenskog žiga koju treba zatražiti, ako usluga zahtijeva određenu.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Obavezne su samo `TSA_SERVER_ENABLED` i `TSA_SERVER_URL`. Ostale postavke su neobavezne i potrebne su samo ako ih vaša
usluga vremenskog žiga zahtijeva.

Više informacija dostupno je u [odjeljku o vremenskim žigovima](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
