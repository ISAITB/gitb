Povratni pozivi [prilagođenih testnih usluga](https://www.itb.ec.europa.eu/docs/services/latest/) **omogućeni su** bez zahtjeva za navođenje valjanih **API ključeva**. Takvi se povratni pozivi upućuju tijekom testnih sesija radi:

- Obavještavanja testnog mehanizma o dovršetku koraka `receive` na čekanju (ili koraka `interact` s omogućenim obrađivačem).
- Slanja poruka za dodavanje u **zapisnik testne sesije**.

Trenutačna konfiguracija znači da:

- REST povratni pozivi su %s.
- SOAP povratni pozivi su %s.
- Od testnih usluga ne zahtijeva se valjan API ključ za upućivanje povratnih poziva.

Onemogućeni API ključevi očekivana su postavka jer trenutačno radite u **razvojnom načinu**. Za produkcijsku instancu snažno se preporučuje, iako nije obavezno, onemogućiti neiskorištene API-je povratnih poziva i zahtijevati API ključeve ako se povratni pozivi očekuju.

#### Kako upravljati postavkama povratnih poziva?

Za pregled i upravljanje postavkama povratnih poziva testnih usluga otvorite [zaslon administracije sustava](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativno, povratnim pozivima možete upravljati i putem varijabli okruženja komponente `gitb-ui` na sljedeći način:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
  ...
```

Više informacija o dostupnim varijablama okruženja nalazi se u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

