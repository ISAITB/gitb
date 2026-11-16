Der benutzerdefinierte Dienst %s mit der Kennung `%s` **arbeitet nicht korrekt**. Die Dienstprüfung hat folgenden Fehler gemeldet:
```
%s
```

#### Welche Auswirkungen hat das?

Wird dieser Testdienst in Testfällen aktiv als Handler für die entsprechenden Testschritte verwendet, schlagen diese Schritte
fehl. Um festzustellen, wo dieser Dienst verwendet wird, suchen Sie nach %s-Schritten, die `$DOMAIN{%s}` als Attribut
`handler` definieren.

#### Wie lässt sich das beheben?

Um dieses Problem zu beheben:
1. Stellen Sie sicher, dass der Dienst unter `%s` erreichbar ist.
2. Stellen Sie sicher, dass die Operation `getModuleDefinition()` des Dienstes implementiert ist.

Wird dieser Dienst nicht in Tests verwendet oder soll er offline sein, sollten Sie ihn als **nicht überwacht** festlegen. Dies
können Sie bei der [Bearbeitung der Informationen des Dienstes](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services) tun.
Weitere Informationen zur Operation `getModuleDefinition()`, die für die Statusprüfung verwendet wird, finden Sie in der
[Dokumentation zu den GITB-Testdiensten](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
