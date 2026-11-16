Uzticamais laikspiedolu pakalpojums pašlaik ir **atspējots**. Tā nav problēma, jo uzticamie laikspiedoli ir pilnībā neobligāti.

Pakalpojuma iespējošana pievienos uzticamos laikspiedolus visiem ģenerētajiem PDF ziņojumiem, tostarp:
* Atbilstības ziņojumiem un sertifikātiem.
* Testa gadījumu un testa soļu ziņojumiem.

Darbojoties **produkcijas režīmā**, laba prakse būtu iekļaut uzticamos laikspiedolus kā daļu no (neobligātajiem) parakstiem. Ņemiet vērā, ka laikspiedoli un digitālie paraksti kopumā ir pilnībā neobligāti, un to izlaišana nekādā veidā neietekmēs Test Bed darbību.

#### Kā iespējot pakalpojumu?

Uzticamo laikspiedolu pakalpojumu pārvalda ar vides mainīgajiem. Lai iespējotu pakalpojumu, pielāgojiet `gitb-ui` komponenta konfigurāciju šādi (pieņemot, ka tiek izmantots Docker Compose):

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

Tikai `TSA_SERVER_ENABLED` un `TSA_SERVER_URL` ir obligāti. Pārējie iestatījumi ir neobligāti un nepieciešami tikai tad, ja jūsu laikspiedolu pakalpojumam tie ir vajadzīgi.

Plašāku informāciju skatiet [laikspiedolu sadaļā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
