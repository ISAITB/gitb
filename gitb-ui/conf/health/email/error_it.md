Il servizio email (SMTP) è abilitato ma non funziona correttamente. La verifica del servizio ha segnalato il seguente errore:
```
%s
```

#### Qual è l'impatto?

Le operazioni di Test Bed continueranno a funzionare indipendentemente dal fatto che l'invio di email non riesca. Ci sono tuttavia casi in cui ciò può causare problemi:

* Le email per gli amministratori, come le notifiche di auto-registrazione e i promemoria per l'input delle sessioni di test, non saranno inviate.
* Se il contatto con il supporto è abilitato (attualmente **%s**), gli utenti riceveranno errori quando invieranno il modulo di contatto.

#### Come risolvere il problema?

Accedere alla [schermata di amministrazione di sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) e correggere le impostazioni email correnti. Come soluzione temporanea le email possono anche essere disabilitate. In tal modo le notifiche non saranno inviate e gli utenti non vedranno più il collegamento **Contatta il supporto**.
