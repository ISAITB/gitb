Die Kommunikation der Testengine arbeitet **nicht korrekt**. Dies bedeutet, dass die Komponenten `gitb-ui` und `gitb-srv` nicht
miteinander kommunizieren können. Die durchgeführten Tests und gemeldeten Fehler sind unten aufgeführt.

**Test 1:** Zugriff von `gitb-ui` auf `gitb-srv` - **%s**
```
%s
```

**Test 2:** Zugriff von `gitb-srv` auf `gitb-ui` (Aktualisierungen des Sitzungsstatus) - **%s**
```
%s
```

**Test 3:** Zugriff von `gitb-srv` auf `gitb-ui` (Abruf von Ressourcen) - **%s**
```
%s
```

#### Welche Auswirkungen hat das?

Ist die Kommunikation zwischen `gitb-ui` und `gitb-srv` unterbrochen, bedeutet dies:
* Benutzer können keine **Testsitzungen starten**.
* Administratoren können **Testfalldefinitionen nicht anzeigen**.

#### Wie lässt sich das beheben?

Gehen Sie zur Behebung dieses Problems die folgenden Schritte der Reihe nach durch:
1. Stellen Sie sicher, dass `gitb-srv` läuft.
2. Falls Sie für `gitb-ui` über die Variable `WEB_CONTEXT_ROOT` einen [benutzerdefinierten Kontextpfad](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   festgelegt haben, stellen Sie sicher, dass die `REPOSITORY_ROOT_URL` von `gitb-srv` entsprechend gesetzt ist. Diese sind derzeit
   als `%s` bzw. `%s` gesetzt.
3. Stellen Sie sicher, dass die Variablen `HMAC_KEY` für `gitb-ui` und `gitb-srv` übereinstimmen. Diese sind derzeit %s.
4. Prüfen Sie Ihre interne Netzwerkkonfiguration, um sicherzustellen, dass nichts den Zugriff zwischen `gitb-ui` und `gitb-srv` blockiert.

Weitere Informationen finden Sie im [Installationsleitfaden für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
