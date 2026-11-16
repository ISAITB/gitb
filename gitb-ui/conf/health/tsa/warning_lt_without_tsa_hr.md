Usluga pouzdanog vremenskog žiga trenutačno je **onemogućena**, ali je Test Bed konfiguriran tako da u PDF potpise uključuje podatke za dugoročnu validaciju (varijabla okruženja `SIGNATURE_LT_ENABLED` postavljena je na `true`).

#### Kakav je utjecaj?

Podaci za dugoročnu validaciju (certifikati i informacije o opozivu, što rezultira potpisima na razini PAdES **B-LT**) mogu se dodati samo potpisima koji uključuju pouzdani vremenski žig. Budući da nije omogućena nijedna usluga vremenskog žiga, konfigurirana razina B-LT **neće biti postignuta**. PDF izvješća konfigurirana s digitalnim potpisima i dalje će se generirati i potpisivati, ali samo na osnovnoj razini **B-B** i bez ikakvih podataka za validaciju. Digitalni potpisi su neobavezni, pa to ni na koji način ne utječe na rad sustava Test Bed.

#### Kako to riješiti?

Trebate ili omogućiti uslugu pouzdanog vremenskog žiga ili, ako podaci za dugoročnu validaciju nisu potrebni, postaviti `SIGNATURE_LT_ENABLED` na `false`. Uslugom pouzdanog vremenskog žiga upravlja se putem varijabli okruženja. Za njezino omogućavanje prilagodite konfiguraciju komponente `gitb-ui` na sljedeći način (uz pretpostavku korištenja alata Docker Compose):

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

Obavezne su samo `TSA_SERVER_ENABLED` i `TSA_SERVER_URL`. Ostale postavke su neobavezne i potrebne su samo ako ih vaša usluga vremenskog žiga zahtijeva.

Više informacija dostupno je u [odjeljku o vremenskim žigovima](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
