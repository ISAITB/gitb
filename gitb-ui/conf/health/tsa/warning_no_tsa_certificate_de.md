Der Dienst für vertrauenswürdige Zeitstempel ist **aktiviert** und **funktioniert**, die von ihm gelieferten Zeitstempel **enthalten jedoch nicht das Zertifikat des Dienstes**. Gleichzeitig ist die Test Bed so konfiguriert, dass PDF-Signaturen Daten zur langfristigen Validierung enthalten (die Umgebungsvariable `SIGNATURE_LT_ENABLED` ist auf `true` gesetzt).

#### Welche Auswirkungen hat das?

Daten zur langfristigen Validierung (Zertifikate und Sperrinformationen, die zu Signaturen des PAdES-Niveaus **B-LT** führen) werden auch für das Zertifikat des Dienstes gesammelt, der den vertrauenswürdigen Zeitstempel ausgestellt hat. Da der Dienst sein Zertifikat nicht bereitstellt, **können keine Validierungsdaten für den Zeitstempel hinzugefügt werden**. PDF-Berichte, die so konfiguriert sind, dass sie digitale Signaturen enthalten, werden weiterhin erzeugt und signiert, und zwar mit einem vertrauenswürdigen Zeitstempel und den Validierungsdaten des Signaturzertifikats. Validatoren, die das Zertifikat des Zeitstempeldienstes nicht anderweitig abrufen können, sind jedoch unter Umständen nicht in der Lage, den Zeitstempel zu überprüfen. Digitale Signaturen sind optional, sodass dies die Abläufe des Test Bed in keiner Weise beeinträchtigt.

#### Wie lässt sich das beheben?

Die Zeitstempelanfragen fordern den Dienst immer auf, sein Zertifikat einzubinden. Ob ein Zertifikat in den Zeitstempeln enthalten ist, entscheidet daher der Dienst, den Sie verwenden. Sie sollten entweder einen Dienst verwenden, der sein Zertifikat in den ausgestellten Zeitstempeln mitliefert, oder, falls keine Daten zur langfristigen Validierung benötigt werden, `SIGNATURE_LT_ENABLED` auf `false` setzen. Der Dienst ist derzeit wie folgt konfiguriert (alle Einstellungen sind Umgebungsvariablen der Komponente `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s Sekunden
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Weitere Informationen zur Einrichtung finden Sie auch im [Abschnitt zu Zeitstempeln](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
des [Installationsleitfadens für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
