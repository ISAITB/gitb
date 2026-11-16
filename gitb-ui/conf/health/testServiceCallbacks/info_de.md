Callbacks von [benutzerdefinierten Testdiensten](https://www.itb.ec.europa.eu/docs/services/latest/) sind **aktiviert**, ohne dass gültige **API-Schlüssel** angegeben werden müssen. Solche Callbacks erfolgen während der Testsitzungen, um:

- die Testengine zu benachrichtigen, ausstehende `receive`-Schritte (oder durch Handler unterstützte `interact`-Schritte) abzuschließen.
- Nachrichten zu senden, die in das **Protokoll der Testsitzung** aufgenommen werden.

Die aktuelle Konfiguration bedeutet, dass:

- REST-Callbacks %s sind.
- SOAP-Callbacks %s sind.
- Testdienste keinen gültigen API-Schlüssel angeben müssen, um Callbacks auszulösen.

Dass API-Schlüssel deaktiviert sind, ist eine erwartete Einstellung, da Sie derzeit im **Entwicklungsmodus** arbeiten. Für eine Produktivinstanz wird dringend, wenn auch nicht zwingend, empfohlen, nicht genutzte Callback-APIs zu deaktivieren und API-Schlüssel zu verlangen, sofern Callbacks erwartet werden.

#### Wie werden die Callback-Einstellungen verwaltet?

Um die Callback-Einstellungen der Testdienste anzuzeigen und zu verwalten, öffnen Sie die [Bildschirmseite der Systemverwaltung](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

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
  ...
```

Weitere Informationen zu den verfügbaren Umgebungsvariablen finden Sie im [Installationsleitfaden für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
