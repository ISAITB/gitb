Der Dienst für vertrauenswürdige Zeitstempel ist derzeit **deaktiviert**, die Test Bed ist jedoch so konfiguriert, dass PDF-Signaturen Daten zur langfristigen Validierung enthalten (die Umgebungsvariable `SIGNATURE_LT_ENABLED` ist auf `true` gesetzt).

#### Welche Auswirkungen hat das?

Daten zur langfristigen Validierung (Zertifikate und Sperrinformationen, die zu Signaturen des PAdES-Niveaus **B-LT** führen) können nur zu Signaturen mit einem vertrauenswürdigen Zeitstempel hinzugefügt werden. Da kein Zeitstempeldienst aktiviert ist, **wird das konfigurierte Niveau B-LT nicht erreicht**. PDF-Berichte, die so konfiguriert sind, dass sie digitale Signaturen enthalten, werden weiterhin erzeugt und signiert, jedoch nur mit dem Basisniveau **B-B** und ohne Validierungsdaten. Digitale Signaturen sind optional, sodass dies die Abläufe des Test Bed in keiner Weise beeinträchtigt.

#### Wie lässt sich das beheben?

Sie sollten entweder den Dienst für vertrauenswürdige Zeitstempel aktivieren oder, falls keine Daten zur langfristigen Validierung benötigt werden, `SIGNATURE_LT_ENABLED` auf `false` setzen. Der Dienst für vertrauenswürdige Zeitstempel wird über Umgebungsvariablen verwaltet. Um ihn zu aktivieren, passen Sie die Konfiguration der Komponente `gitb-ui` wie folgt an (bei Verwendung von Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Auf true setzen, um den Dienst zu aktivieren.
     - TSA_SERVER_ENABLED = true
     # Die Hostadresse, unter der der Zeitstempeldienst von gitb-ui erreicht werden kann.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Optional: die maximale Wartezeit (in Sekunden) auf den Zeitstempeldienst (Standard 30).
     - TSA_SERVER_TIMEOUT = 30
     # Optional: auf true setzen, wenn der Zeitstempeldienst eine Authentifizierung erfordert (HTTP-Basisauthentifizierung).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Optional: der Objektidentifikator der anzufordernden Zeitstempelrichtlinie, falls der Dienst eine bestimmte erfordert.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Nur `TSA_SERVER_ENABLED` und `TSA_SERVER_URL` sind erforderlich. Die übrigen Einstellungen sind optional und nur notwendig, falls Ihr Zeitstempeldienst sie erfordert.

Weitere Informationen finden Sie im [Abschnitt zu Zeitstempeln](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
des [Installationsleitfadens für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
