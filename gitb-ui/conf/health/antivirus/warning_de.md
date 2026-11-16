Der Dienst zur Virenprüfung ist derzeit **deaktiviert**. Da Sie im **Produktivmodus** arbeiten, ist dies als wichtige Sicherheitslücke zu betrachten, die behoben werden sollte.

#### Welche Auswirkungen hat das?

Ein deaktivierter Virenprüfungsdienst führt zu keinen Fehlermeldungen, bedeutet jedoch, dass Datei-Uploads von Benutzern derzeit
nicht geprüft werden. Dazu gehören:

* **Testsuites**, die von Community-Administratoren hochgeladen werden.
* **Konfigurationseigenschaften** auf allen Ebenen (Domäne, Organisation, System, Konformitätserklärung), die vom Typ `binary` sind.
* **Uploads von Administratoren**, etwa Ressourcen von Communities und Systemen, Badges und Datenarchive.
* **Eingaben in Testsitzungen** für `interact`-Schritte, die Datei-Uploads sind.

Da Sie im **Produktivmodus** arbeiten, wird davon ausgegangen, dass Endbenutzer auf Ihre Instanz des Test Bed zugreifen.
Je nach Konfiguration Ihrer Tests könnten Sie anfällig für schädliche Dateien sein, die von Nicht-Administratoren hochgeladen und
unentdeckt bleiben.

#### Wie wird der Dienst aktiviert?

Der Virenprüfungsdienst wird über Umgebungsvariablen verwaltet. Um den Dienst zu aktivieren, passen Sie die Konfiguration
der Komponente `gitb-ui` wie folgt an (bei Verwendung von Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Auf true setzen, um den Dienst zu aktivieren.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Die Hostadresse, unter der der Virenprüfungsdienst von gitb-ui erreicht werden kann.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Der Port, auf dem der Virenprüfungsdienst lauscht.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Weitere Informationen finden Sie im [Abschnitt zur Virenprüfung](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
des [Installationsleitfadens für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
