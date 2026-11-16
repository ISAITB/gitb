Der E-Mail-Dienst (SMTP) ist derzeit **deaktiviert**. Da Sie im **Produktivmodus** arbeiten, sollten Sie in Betracht ziehen, E-Mails zu aktivieren.

Für eine Instanz des Test Bed im **Produktivmodus** kann es wünschenswert sein, E-Mails zu aktivieren, insbesondere damit Benutzer die Funktion
**Support kontaktieren** des Test Bed nutzen können.

#### Wie wird der Dienst aktiviert?

Um Ihre E-Mail-Einstellungen anzuzeigen, zu verwalten und zu testen, öffnen Sie die [Bildschirmseite der Systemverwaltung](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativ können Sie die E-Mail-Einstellungen auch über Umgebungsvariablen der Komponente `gitb-ui` festlegen, wie folgt:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - EMAIL_ENABLED=true
     - EMAIL_SMTP_HOST=mail.my.org
     - EMAIL_SMTP_PORT=25
     - EMAIL_SMTP_AUTH_ENABLED=true
     - EMAIL_SMTP_AUTH_USERNAME=a_username
     - EMAIL_SMTP_AUTH_PASSWORD=a_password
     - EMAIL_FROM=contact@my.org
     - EMAIL_TO=support@my.org
  ...
```

Weitere Informationen zu den verfügbaren Umgebungsvariablen finden Sie im [Abschnitt zu E-Mails](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
des [Installationsleitfadens für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
