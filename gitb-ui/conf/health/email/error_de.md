Der E-Mail-Dienst (SMTP) ist aktiviert, arbeitet aber nicht korrekt. Die Dienstprüfung hat folgenden Fehler gemeldet:
```
%s
```

#### Welche Auswirkungen hat das?

Der Betrieb des Test Bed läuft unabhängig davon weiter, ob der Versand zugehöriger E-Mails fehlschlägt. Dennoch kann dies in einigen
Fällen Probleme verursachen:

* E-Mails an Administratoren, etwa Benachrichtigungen zur Selbstregistrierung und Erinnerungen für die Eingabe in Testsitzungen, werden nicht versendet.
* Ist die Kontaktaufnahme mit dem Support aktiviert (derzeit **%s**), erhalten Benutzer beim Absenden des Kontaktformulars Fehlermeldungen.

#### Wie lässt sich das beheben?

Öffnen Sie die [Bildschirmseite der Systemverwaltung](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) und korrigieren Sie die aktuellen E-Mail-Einstellungen. Als vorübergehende Lösung
können E-Mails auch deaktiviert werden. Dadurch werden keine Benachrichtigungen mehr versendet, und Benutzer sehen den Link **Support kontaktieren** nicht mehr.
