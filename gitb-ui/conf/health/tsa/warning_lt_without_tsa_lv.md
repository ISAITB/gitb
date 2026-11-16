Uzticamais laikspiedolu pakalpojums pašlaik ir **atspējots**, taču Test Bed ir konfigurēts iekļaut PDF parakstos ilgtermiņa validācijas datus (vides mainīgais `SIGNATURE_LT_ENABLED` ir iestatīts uz `true`).

#### Kāda ir ietekme?

Ilgtermiņa validācijas dati (sertifikāti un atsaukšanas informācija, kā rezultātā parakstiem ir PAdES **B-LT** līmenis) var tikt pievienoti tikai parakstiem, kuros ir uzticams laikspiedols. Tā kā neviens laikspiedolu pakalpojums nav iespējots, konfigurētais B-LT līmenis **netiks sasniegts**. PDF ziņojumi, kas konfigurēti ar digitālo parakstu iekļaušanu, joprojām tiks ģenerēti un parakstīti, bet tikai ar pamata līmeni **B-B** un bez validācijas datiem. Digitālie paraksti ir neobligāti, tāpēc tas nekādā veidā neietekmē Test Bed darbību.

#### Kā to novērst?

Jums jāiespējo uzticamais laikspiedolu pakalpojums vai, ja ilgtermiņa validācijas dati nav nepieciešami, jāiestata `SIGNATURE_LT_ENABLED` uz `false`. Uzticamo laikspiedolu pakalpojumu pārvalda ar vides mainīgajiem. Lai to iespējotu, pielāgojiet `gitb-ui` komponenta konfigurāciju šādi (pieņemot, ka tiek izmantots Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Iestatiet true, lai iespējotu pakalpojumu.
     - TSA_SERVER_ENABLED = true
     # Resursdatora adrese, kurā gitb-ui var piekļūt laikspiedolu pakalpojumam.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Neobligāti: maksimālais laiks (sekundēs), cik gaidīt laikspiedolu pakalpojumu (noklusējums 30).
     - TSA_SERVER_TIMEOUT = 30
     # Neobligāti: iestatiet true, ja laikspiedolu pakalpojumam nepieciešama autentifikācija (HTTP basic autentifikācija).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Neobligāti: pieprasītās laikspiedola politikas objekta identifikators, ja pakalpojumam nepieciešama konkrēta politika.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Tikai `TSA_SERVER_ENABLED` un `TSA_SERVER_URL` ir obligāti. Pārējie iestatījumi ir neobligāti un nepieciešami tikai tad, ja laikspiedolu pakalpojumam tie ir vajadzīgi.

Plašāku informāciju skatiet [laikspiedolu sadaļā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
