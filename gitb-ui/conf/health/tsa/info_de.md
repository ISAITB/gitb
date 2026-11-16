Der Dienst für vertrauenswürdige Zeitstempel ist derzeit **deaktiviert**. Dies ist kein Problem, da vertrauenswürdige Zeitstempel
vollständig optional sind.

Wird der Dienst aktiviert, werden vertrauenswürdige Zeitstempel in alle erzeugten PDF-Berichte aufgenommen, darunter:
* Konformitätsberichte und Zertifikate.
* Berichte zu Testfällen und Testschritten.

Im **Produktivbetrieb** ist es empfehlenswert, vertrauenswürdige Zeitstempel als Teil Ihrer (optionalen) Signaturen einzubinden. Beachten Sie, dass
Zeitstempel und digitale Signaturen insgesamt vollständig optional sind und ihr Fehlen die Abläufe des Test Bed in keiner Weise beeinträchtigt.

#### Wie wird der Dienst aktiviert?

Der Dienst für vertrauenswürdige Zeitstempel wird über Umgebungsvariablen verwaltet. Um den Dienst zu aktivieren, passen Sie die
Konfiguration der Komponente `gitb-ui` wie folgt an (bei Verwendung von Docker Compose):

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
     # Optional: die Objektkennung (OID) der anzufordernden Zeitstempelrichtlinie, falls der Dienst eine bestimmte erfordert.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Nur `TSA_SERVER_ENABLED` und `TSA_SERVER_URL` sind erforderlich. Die übrigen Einstellungen sind optional und nur nötig, wenn Ihr
Zeitstempeldienst sie verlangt.

Weitere Informationen finden Sie im [Abschnitt zu Zeitstempeln](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
des [Installationsleitfadens für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
