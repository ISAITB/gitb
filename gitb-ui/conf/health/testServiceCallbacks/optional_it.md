Le [richiamate dai servizi di test personalizzati](https://www.itb.ec.europa.eu/docs/services/latest/) sono **abilitate** con le **chiavi API** impostate come **facoltative**. Queste richiamate vengono effettuate durante le sessioni di test per:

- Notificare al motore di test di completare i passaggi `receive` in sospeso (o i passaggi `interact` gestiti da un handler).
- Inviare messaggi da aggiungere al **registro della sessione di test**.

La configurazione attuale significa che:

- Le richiamate REST sono %s.
- Le richiamate SOAP sono %s.
- I servizi di test possono includere l'intestazione HTTP `ITB-API-KEY` con la propria chiave API per effettuare le richiamate. Se viene fornita, la chiave API viene verificata e la richiamata viene rifiutata se non è valida. Se non viene fornita alcuna chiave API, la richiamata viene comunque accettata.

Si tratta di una **fase transitoria**, pensata per consentire l'aggiornamento graduale dei servizi di test esistenti affinché forniscano la propria chiave API.

#### Qual è l'impatto?

Finché le chiavi API sono facoltative, un servizio esterno potrebbe inviare una notifica per qualsiasi sessione di test attiva, purché ne conosca l'identificativo. Per questo motivo, questa impostazione deve essere considerata temporanea.

Le richiamate accettate senza chiave API vengono segnalate come avvisi nel **registro del motore di test** (una volta per sessione di test e per chiamante), così da individuare i servizi che devono ancora essere aggiornati. Non sono incluse nei registri delle sessioni di test.

#### Come completare la transizione?

Una volta che tutti i servizi di test forniscono la propria chiave API, disattivi l'opzione **Le chiavi API sono facoltative** in modo che le chiavi API siano richieste per tutte le richiamate. Può visualizzare e gestire le impostazioni delle richiamate dei servizi di test nella [schermata di amministrazione del sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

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
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Ulteriori informazioni sulle variabili d'ambiente disponibili sono riportate nella [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
