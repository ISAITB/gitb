Die Callback-Endpunkte der Testengine sind **localhost-Adressen**. Dies bedeutet, dass externe Testkomponenten und zu testende Systeme
die Testengine `gitb-srv` nur dann aufrufen können, wenn sie sich auf demselben Host befinden. Werden solche Aufrufe erwartet, führt dies in der Regel zu Fehlern.
Werden keine direkten Aufrufe der Testengine erwartet, ergeben sich daraus keine Probleme.

Callbacks an die Testengine werden in zwei Fällen verwendet:
* Wenn Testfälle **Nachrichten empfangen** von zu testenden Systemen.
* Wenn [benutzerdefinierte Erweiterungsdienste](https://www.itb.ec.europa.eu/docs/services/latest/) verwendet werden und Eingaben für
  die **Protokolle der Testsitzungen** liefern.

Die dafür zuständigen Endpunkte der Testengine lauschen unter einer `CALLBACK_ROOT_URL`, die als Variable der Komponente `gitb-srv` definiert wird
(bei Verwendung von Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Die Wurzel-URL aller Callback-Endpunkte der Testengine.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Die derzeit konfigurierte `CALLBACK_ROOT_URL` lautet `%s`.

Wenn Sie wie beschrieben Aufrufe an die Testengine erwarten, stellen Sie sicher, dass diese URL korrekt konfiguriert ist. Beachten Sie, dass
es davon abhängt, ob die Testengine öffentlich oder nur lokal erreichbar sein soll, welche Testfälle Sie verwenden und wie die Testengine
von unterstützenden Testdiensten angesprochen wird. Weitere Informationen finden Sie im [Abschnitt zur Zugriffs-URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
des [Installationsleitfadens für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
