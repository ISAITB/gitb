Uzticamais laikspiedolu pakalpojums ir iespējots, taču darbojas nepareizi. Pakalpojuma pārbaude ziņoja par šādu kļūdu:
```
%1$s
```

#### Kāda ir ietekme?

Iespējots, bet nedarbojošs uzticamais laikspiedolu pakalpojums nozīmē, ka PDF ziņojumi, kas konfigurēti ar digitālo parakstu iekļaušanu, tiks izveidoti **bez uzticama laikspiedola** to parakstos. Tas nozīmē arī to, ka šiem parakstiem nevar pievienot ilgtermiņa validācijas datus (ja ir iestatīts `SIGNATURE_LT_ENABLED`). Tas ietekmē:

* Atbilstības ziņojumus un sertifikātus.
* Testa gadījumu un testa soļu ziņojumus.

Kamēr šī problēma saglabājas, testu izpilde, citas administratīvās darbības un PDF ziņojumu ģenerēšana netiks ietekmētas. Katrs neizdevies laikspiedola pieprasījums tiek reģistrēts kā brīdinājums komponentā `gitb-ui`.

#### Kā to novērst?

Uzticamais laikspiedolu pakalpojums ir iespējots, jo vides mainīgais `TSA_SERVER_ENABLED` ir iestatīts uz `true`. Ātrs risinājums ir iestatīt to uz `false`, lai īslaicīgi deaktivizētu laikspiedolu pieprasījumus (tad ziņojumi tiks parakstīti arī bez laikspiedoliem).

Lai problēmu novērstu pilnībā, jums jānoskaidro, kāpēc konfigurētais pakalpojums nav pieejams komponentam `gitb-ui` vai nepieņem tā pieprasījumus. Pakalpojums ir konfigurēts šādi (visi iestatījumi ir komponenta `gitb-ui` vides mainīgie):

* `TSA_SERVER_URL`: `%2$s`. Pārbaudiet, vai šī adrese ir pareiza un pieejama komponentam `gitb-ui` (ņemot vērā jebkuru starpniekserveri).
* `TSA_SERVER_TIMEOUT`: %3$s sekundes. Tas ir maksimālais laiks, cik gaidīt pakalpojumu (savienojuma izveidei un atbildei). Palieliniet to, ja pakalpojums atbild lēni.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Ja pakalpojumam nepieciešama autentifikācija, iestatiet to uz `true` un norādiet pieteikšanās datus (HTTP basic autentifikācija) caur `TSA_SERVER_USERNAME` un `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Ja pakalpojumam nepieciešama konkrēta laikspiedola politika, šeit norādiet tās objekta identifikatoru (piem., `1.2.3.4`). Pretējā gadījumā atstājiet tukšu.

Plašāku informāciju par uzstādīšanu skatiet [laikspiedolu sadaļā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
