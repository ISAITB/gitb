Callbacks der Testengine arbeiten **nicht korrekt**. Die Prüfung der Testengine `gitb-srv` hat folgenden Fehler gemeldet:
```
%s
```

#### Welche Auswirkungen hat das?

Solange die Komponente `gitb-srv` nicht läuft:
* Können Benutzer keine **Testsitzungen starten**.
* Können Administratoren **Testfalldefinitionen nicht anzeigen**.

#### Wie lässt sich das beheben?

Gehen Sie zur Behebung dieses Problems die folgenden Schritte der Reihe nach durch:
1. Stellen Sie sicher, dass `gitb-srv` läuft.
2. Prüfen Sie Ihre interne Netzwerkkonfiguration, um sicherzustellen, dass nichts den Zugriff zwischen `gitb-ui` und `gitb-srv` blockiert.

Weitere Informationen finden Sie im [Installationsleitfaden für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
