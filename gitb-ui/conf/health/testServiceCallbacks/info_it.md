Le richiamate dei [servizi di test personalizzati](https://www.itb.ec.europa.eu/docs/services/latest/) sono **abilitate**, ma senza richiedere l'uso di **chiavi API** valide. Tali richiamate sono effettuate durante le sessioni di test per:

- Notificare al motore di test il completamento dei passi `receive` in attesa (o dei passi `interact` gestiti da un servizio).
- Inviare messaggi da aggiungere al **log della sessione di test**.

La configurazione attuale comporta che:

- Le richiamate REST sono %s.
- Le richiamate SOAP sono %s.
- I servizi di test non devono fornire una chiave API valida per effettuare le richiamate.

Avere le chiavi API disabilitate è un'impostazione prevista, dato che l'istanza è in esecuzione in **modalità di sviluppo**. Per un'istanza di produzione è fortemente consigliato, sebbene non obbligatorio, disabilitare le API di richiamata non utilizzate e richiedere le chiavi API qualora siano previste delle richiamate.

#### Come gestire le impostazioni delle richiamate?

Per visualizzare e gestire le impostazioni delle richiamate dei servizi di test accedere alla [schermata di amministrazione di sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

In alternativa, è possibile gestire le richiamate tramite variabili d'ambiente impostate sul componente `gitb-ui`, come segue:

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

Ulteriori informazioni sulle variabili d'ambiente disponibili sono riportate nella [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
