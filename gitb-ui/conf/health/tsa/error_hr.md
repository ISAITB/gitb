Usluga pouzdanog vremenskog žiga je omogućena, ali ne radi ispravno. Provjera usluge prijavila je sljedeću pogrešku:
```
%1$s
```

#### Kakav je utjecaj?

Omogućena, ali neispravna usluga pouzdanog vremenskog žiga znači da će izrada PDF izvješća konfiguriranih za uključivanje
digitalnih potpisa **biti neuspješna**, a potpisi će nastati **bez pouzdanog vremenskog žiga**. To znači i da se podaci za
dugoročnu validaciju (ako je postavljen `SIGNATURE_LT_ENABLED`) ne mogu dodati tim potpisima. To utječe na:

* Izvješća i potvrde o sukladnosti.
* Izvješća o testnim slučajevima i koracima testa.

Dok problem traje, neće biti utjecaja na izvršavanje testova, ostale administrativne radnje ni izradu PDF izvješća.
Svaki neuspješan zahtjev za vremenski žig komponenta `gitb-ui` bilježi kao upozorenje.

#### Kako to riješiti?

Usluga pouzdanog vremenskog žiga omogućena je jer je varijabla okruženja `TSA_SERVER_ENABLED` postavljena na `true`.
Brzo privremeno rješenje je postaviti je na `false` radi privremene deaktivacije zahtjeva za vremenski žig (izvješća će se tada također potpisivati bez vremenskih žigova).

Za potpuno rješenje trebate istražiti zašto konfigurirana usluga nije dostupna komponenti `gitb-ui` ili ne prihvaća njezine zahtjeve.
Usluga je trenutno konfigurirana na sljedeći način (sve postavke su varijable okruženja komponente `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Provjerite je li ta adresa ispravna i dostupna komponenti `gitb-ui` (uzimajući u obzir eventualni proxy).
* `TSA_SERVER_TIMEOUT`: %3$s sekundi. Ovo je maksimalno vrijeme čekanja na uslugu (za povezivanje i odgovor). Povećajte ga ako usluga sporo odgovara.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Ako usluga zahtijeva autentifikaciju, postavite ovo na `true` i unesite vjerodajnice
  (HTTP basic autentifikacija) u `TSA_SERVER_USERNAME` i `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Ako usluga zahtijeva određenu politiku vremenskog žiga, ovdje postavite njezin identifikator objekta
  (npr. `1.2.3.4`). Inače ostavite prazno.

Više informacija o postavljanju potražite u
[odjeljku o vremenskim žigovima](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
