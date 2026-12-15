Callbacks von [benutzerdefinierten Testdiensten](https://www.itb.ec.europa.eu/docs/services/latest/) sind **aktiviert**, wobei **API-Schlüssel** **optional** sind. Solche Callbacks erfolgen während der Testsitzungen, um:

- die Testengine zu benachrichtigen, ausstehende `receive`-Schritte (oder durch Handler unterstützte `interact`-Schritte) abzuschließen.
- Nachrichten zu senden, die in das **Protokoll der Testsitzung** aufgenommen werden.

Die aktuelle Konfiguration bedeutet, dass:

- REST-Callbacks sind %s.
- SOAP-Callbacks sind %s.
- Testdienste können den HTTP-Header `ITB-API-KEY` mit ihrem API-Schlüssel übermitteln, um Callbacks auszulösen. Wird ein API-Schlüssel angegeben, wird er geprüft und der Callback abgelehnt, wenn er ungültig ist. Wird kein API-Schlüssel angegeben, wird der Callback dennoch akzeptiert.

Dies ist eine **Übergangsphase**, die es ermöglicht, bestehende Testdienste schrittweise so zu aktualisieren, dass sie ihren API-Schlüssel übermitteln.

#### Welche Auswirkungen hat das?

Solange API-Schlüssel optional sind, könnte ein externer Dienst eine Benachrichtigung für jede aktive Testsitzung senden, sofern er deren Kennung kennt. Aus diesem Grund sollte diese Einstellung nur vorübergehend verwendet werden.

Callbacks, die ohne API-Schlüssel akzeptiert werden, werden im **Protokoll der Testengine** als Warnungen vermerkt (einmal pro Testsitzung und Aufrufer). Sie werden nicht in die Protokolle der Testsitzungen aufgenommen. So lassen sich die Dienste ermitteln, die noch aktualisiert werden müssen.

#### Wie wird der Übergang abgeschlossen?

Sobald alle Testdienste ihren API-Schlüssel übermitteln, deaktivieren Sie die Option **API-Schlüssel sind optional**, sodass für alle Callbacks API-Schlüssel erforderlich sind. Sie können die Callback-Einstellungen der Testdienste auf der [Bildschirmseite der Systemverwaltung](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) einsehen und verwalten.

Alternativ können Sie die Callbacks auch über Umgebungsvariablen der Komponente `gitb-ui` verwalten, wie folgt:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Weitere Informationen zu den verfügbaren Umgebungsvariablen finden Sie im [Installationsleitfaden für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
