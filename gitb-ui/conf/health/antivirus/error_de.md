Der Dienst zur Virenprüfung ist aktiviert, arbeitet aber nicht korrekt. Die Dienstprüfung hat folgenden Fehler gemeldet:
```
%s
```

#### Welche Auswirkungen hat das?

Ein aktivierter, aber nicht funktionierender Virenprüfungsdienst führt dazu, dass alle Datei-Uploads von Benutzern **fehlschlagen**. Dazu gehören:
* **Testsuites**, die von Community-Administratoren hochgeladen werden.
* **Konfigurationseigenschaften** auf allen Ebenen (Domäne, Organisation, System, Konformitätserklärung), die vom Typ `binary` sind.
* **Uploads von Administratoren**, etwa Ressourcen von Communities und Systemen, Badges und Datenarchive.
* **Eingaben in Testsitzungen** für `interact`-Schritte, die Datei-Uploads sind.

Aktionen ohne Datei-Uploads funktionieren weiterhin. Auch die Ausführung von Testsitzungen, die keine Uploads von Benutzern
anfordern, funktioniert weiterhin.

#### Wie lässt sich das beheben?

Der Virenprüfungsdienst ist aktiviert, weil die Umgebungsvariable `ANTIVIRUS_SERVER_ENABLED` auf `true` gesetzt ist.
Als schnelle Abhilfe können Sie diese auf `false` setzen, um die Virenprüfungen vorübergehend zu deaktivieren.

Um das Problem vollständig zu lösen, sollten Sie jedoch prüfen, warum der konfigurierte Dienst nicht verfügbar ist oder von der
Komponente `gitb-ui` nicht erreicht werden kann. Die aktuelle Konfiguration (festgelegt über Umgebungsvariablen) lautet wie folgt:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Stellen Sie sicher, dass Ihr Virenprüfungsdienst läuft und anhand der angegebenen Umgebungsvariablen von `gitb-ui` erreichbar ist. Weitere Informationen finden Sie
im [Abschnitt zur Virenprüfung](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
des [Installationsleitfadens für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
