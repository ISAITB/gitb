Il servizio email (SMTP) è attualmente **disabilitato**. Dato che l'istanza è in esecuzione in **modalità di produzione**, vale la pena valutare l'abilitazione delle email.

Per un'istanza di Test Bed in **modalità di produzione**, abilitare le email può essere auspicabile, in particolare per consentire agli utenti di utilizzare la funzione **Contatta il supporto** di Test Bed.

#### Come abilitare il servizio?

Per visualizzare, gestire e verificare le impostazioni email accedere alla [schermata di amministrazione di sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

In alternativa, è possibile impostare le configurazioni email tramite variabili d'ambiente del componente `gitb-ui`, come segue:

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

Ulteriori informazioni sulle variabili d'ambiente disponibili sono riportate nella [sezione sulle email](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
della [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
