Der Dienst für vertrauenswürdige Zeitstempel ist aktiviert, arbeitet aber nicht korrekt. Die Dienstprüfung hat folgenden Fehler gemeldet:
```
%1$s
```

#### Welche Auswirkungen hat das?

Ein aktivierter, aber nicht funktionierender Dienst für vertrauenswürdige Zeitstempel bedeutet, dass PDF-Berichte, die so konfiguriert sind, dass sie digitale Signaturen enthalten, **ohne vertrauenswürdigen Zeitstempel** in ihren Signaturen erzeugt werden. Außerdem können dann keine Daten zur langfristigen Validierung (falls `SIGNATURE_LT_ENABLED` gesetzt ist) zu diesen Signaturen hinzugefügt werden. Dies betrifft:

* Konformitätsberichte und Zertifikate.
* Berichte zu Testfällen und Testschritten.

Solange dieses Problem besteht, hat dies keine Auswirkungen auf die Ausführung von Tests, andere Verwaltungsaktionen oder die Erzeugung von PDF-Berichten. Jede fehlgeschlagene Zeitstempelanfrage wird von der Komponente `gitb-ui` als Warnung protokolliert.

#### Wie lässt sich das beheben?

Der Dienst für vertrauenswürdige Zeitstempel ist aktiviert, weil die Umgebungsvariable `TSA_SERVER_ENABLED` auf `true` gesetzt ist.
Als schnelle Abhilfe können Sie diese auf `false` setzen, um die Zeitstempelanfragen vorübergehend zu deaktivieren (Berichte werden dann auch ohne Zeitstempel signiert).

Um das Problem vollständig zu lösen, sollten Sie jedoch prüfen, warum der konfigurierte Dienst von der Komponente `gitb-ui` nicht erreichbar ist oder seine Anfragen nicht annimmt. Der Dienst ist derzeit wie folgt konfiguriert (alle Einstellungen sind Umgebungsvariablen der Komponente `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Prüfen Sie, ob diese Adresse korrekt ist und von `gitb-ui` erreicht werden kann (auch unter Berücksichtigung eines konfigurierten Proxys).
* `TSA_SERVER_TIMEOUT`: %3$s Sekunden. Dies ist die maximale Wartezeit für den Dienst (für Verbindungsaufbau und Antwort). Erhöhen Sie den Wert, wenn der Dienst langsam antwortet.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Falls der Dienst eine Authentifizierung erfordert, setzen Sie diesen Wert auf `true` und stellen Sie die Zugangsdaten (HTTP-Basisauthentifizierung) über `TSA_SERVER_USERNAME` und `TSA_SERVER_PASSWORD` bereit.
* `TSA_SERVER_POLICY_OID`: %5$s. Falls der Dienst eine bestimmte Zeitstempelrichtlinie erfordert, geben Sie deren Objektidentifikator (z. B. `1.2.3.4`) hier an. Andernfalls lassen Sie das Feld leer.

Weitere Informationen zur Einrichtung finden Sie auch im [Abschnitt zu Zeitstempeln](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
des [Installationsleitfadens für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
