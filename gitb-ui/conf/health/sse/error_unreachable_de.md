Die Kommunikation der Benutzeroberfläche arbeitet **nicht korrekt**. Dies bedeutet, dass die Komponente `gitb-ui` keine Verbindungen über
Server-Sent Events zu ihrem Frontend (das im Browser des Benutzers läuft) aufbauen kann.

#### Welche Auswirkungen hat das?

Können solche Verbindungen nicht hergestellt werden, können Testsitzungen nicht gestartet werden, wenn sie interaktiv über die
Benutzeroberfläche ausgeführt werden (die Tests scheinen zu hängen und laufen nie weiter). Beachten Sie, dass Testsitzungen zwar nicht
interaktiv gestartet werden können, dies aber dennoch möglich ist:

* Über die Benutzeroberfläche, indem Sie die Tests im **Hintergrund** starten.
* Über die **REST-API** (sofern aktiviert).

#### Wie lässt sich das beheben?

Kommunikationsprobleme liegen in der Regel an einem der folgenden Punkte:
* Fehlerhaft konfigurierte **Umgebungsvariablen** im Setup des Test Bed in Bezug auf dessen öffentlichen Pfad.
* Ein fehlerhaft konfigurierter **Reverse-Proxy** oder eine **Firewall** zwischen den Benutzern, die auf den Test Bed zugreifen, und der Komponente `gitb-ui`.

Prüfen Sie zunächst die **Umgebungsvariablen**. Sie müssen sicherstellen, dass die Komponente `gitb-ui` Folgendes korrekt definiert:
* Die Variable `TESTBED_HOME_LINK`, die den vollständigen öffentlichen Pfad festlegt, unter dem Benutzer auf den Test Bed zugreifen. Sie ist derzeit auf
  `%s` gesetzt.
* Die Variable `AUTHENTICATION_COOKIE_PATH`, die den Pfad festlegt, dem das Sitzungscookie der Benutzer zugeordnet wird. Sie ist derzeit auf
  `%s` gesetzt.
* (Optional) die Variable `WEB_CONTEXT_ROOT`, die den internen Web-Kontextpfad der Komponente `gitb-ui` festlegt. Sie ist derzeit auf
  `%s` gesetzt.

Stellen Sie in Bezug auf diese Variablen Folgendes sicher:
1. Alle Variablen sind auf die von Ihnen erwarteten Werte gesetzt.
2. Die Variable `TESTBED_HOME_LINK` endet mit dem Wert von `AUTHENTICATION_COOKIE_PATH`.
3. Falls Sie einen `WEB_CONTEXT_ROOT` definieren und [einen Reverse-Proxy verwenden](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   stellt der Proxy korrekt die Abbildung zwischen dem öffentlichen und dem internen Pfad sicher.
4. Es gibt keine überflüssigen abschließenden Schrägstriche in diesen Eigenschaften, die sie inkonsistent machen würden.

Sind diese Variablen nachweislich korrekt eingerichtet, bleibt als Ursache ein fehlerhaft konfigurierter **Reverse-Proxy oder eine
Firewall**. Server-Sent Events sind gewöhnliche, lang andauernde HTTP-Antworten (vom Typ `text/event-stream`). Daher ist sicherzustellen, dass:
* Kein Proxy und keine Firewall lang andauernde HTTP-Antworten blockiert oder beendet (prüfen Sie Lese- und Leerlauf-Timeouts von Proxys,
  die mindestens einige Minuten betragen sollten).
* Kein Proxy die Antworten des Test Bed puffert oder komprimiert (siehe die Empfehlungen zur Deaktivierung der Proxy-Pufferung).
* Der Proxy das Sitzungscookie der Benutzer an die Komponente `gitb-ui` weitergibt.

Beachten Sie, dass Browser bei vielen geöffneten Tabs des Test Bed über einfaches HTTP/1.1 die Anzahl der Verbindungen pro Website begrenzen
(in der Regel auf 6), was zu Verzögerungen führen kann. Die Verwendung von **HTTP/2** am Reverse-Proxy vermeidet diese Einschränkung.
Je nach Konfiguration finden Sie relevante Fehler möglicherweise auch im Netzwerk-Tab der Entwicklerwerkzeuge Ihres Browsers.

Weitere Informationen finden Sie im [Installationsleitfaden für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), insbesondere in den Abschnitten
[Ermitteln der Zugriffs-URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[Vorbereiten der Grundkonfiguration](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[Konfiguration eines Reverse-Proxys](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) und
[Konfiguration Ihrer Firewall](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
