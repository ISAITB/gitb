Povratni pozivi iz [prilagođenih testnih usluga](https://www.itb.ec.europa.eu/docs/services/latest/) su **omogućeni**, a **API ključevi** su **neobavezni**. Takvi povratni pozivi šalju se tijekom testnih sesija kako bi:

- Obavijestili testni motor da dovrši čekajuće korake `receive` (ili korake `interact` koje obrađuje handler).
- Poslali poruke koje treba dodati u **dnevnik testne sesije**.

Trenutna konfiguracija znači da:

- REST povratni pozivi su %s.
- SOAP povratni pozivi su %s.
- Testne usluge mogu uključiti HTTP zaglavlje `ITB-API-KEY` sa svojim API ključem pri slanju povratnih poziva. Ako je API ključ naveden, provjerava se i povratni poziv se odbija ako je nevažeći. Ako API ključ nije naveden, povratni poziv se i dalje prihvaća.

Ovo je **prijelazna faza** kojom se postojeće testne usluge mogu postupno ažurirati kako bi pružale svoj API ključ.

#### Kakav je utjecaj?

Dok su API ključevi neobavezni, vanjska usluga može poslati obavijest za bilo koju aktivnu testnu sesiju ako zna njezin identifikator. Zbog toga ovu postavku treba smatrati privremenom.

Povratni pozivi koji se prihvaćaju bez API ključa prijavljuju se kao upozorenja u **dnevniku testnog motora** (jednom po testnoj sesiji i pozivatelju), što omogućuje prepoznavanje usluga koje još treba ažurirati. Ne uključuju se u dnevnike testnih sesija.

#### Kako dovršiti prijelaz?

Kada sve testne usluge pruže svoj API ključ, isključite opciju **API ključevi su neobavezni** kako bi API ključevi bili obavezni za sve povratne pozive. Postavke povratnih poziva testnih usluga možete pregledati i upravljati njima na [zaslonu za administraciju sustava](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativno, povratnim pozivima možete upravljati i putem varijabli okruženja postavljenih na komponenti `gitb-ui` na sljedeći način:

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
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Više informacija o dostupnim varijablama okruženja nalazi se u [vodiču za instalaciju u produkciji](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
