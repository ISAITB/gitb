Il servizio di scansione antivirus è attualmente **disabilitato**. Ciò non è considerato un problema, dato che l'istanza è in esecuzione in **modalità di sviluppo**. Quando sarà abilitato, il servizio analizzerà tutti i caricamenti di file, tra cui:

* **Suite di test** caricate dagli amministratori della comunità.
* **Proprietà di configurazione** a tutti i livelli (dominio, organizzazione, sistema, dichiarazione) di tipo `binary`.
* **Caricamenti degli amministratori**, come risorse della comunità e di sistema, badge e archivi di dati.
* **Input delle sessioni di test** per i passi `interact` che sono caricamenti di file.

Un'istanza di Test Bed esposta agli utenti finali dovrebbe operare in **modalità di produzione**. Per un'istanza di produzione è fortemente consigliato, sebbene non obbligatorio, abilitare il servizio di scansione antivirus.

#### Come abilitare il servizio?

Il servizio antivirus è gestito tramite variabili d'ambiente. Per abilitare il servizio occorre adattare la configurazione del componente `gitb-ui` come segue (supponendo l'uso di Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Impostare a true per abilitare il servizio.
     - ANTIVIRUS_SERVER_ENABLED = true
     # L'indirizzo host al quale il servizio antivirus è raggiungibile da gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # La porta su cui il servizio antivirus è in ascolto.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Ulteriori informazioni sono disponibili nella [sezione sull'antivirus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
della [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
