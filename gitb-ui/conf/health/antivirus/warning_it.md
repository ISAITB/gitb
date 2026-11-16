Il servizio di scansione antivirus è attualmente **disabilitato**. Dato che l'istanza è in esecuzione in **modalità di produzione**, ciò è considerato una vulnerabilità importante da risolvere.

#### Qual è l'impatto?

Un servizio di scansione antivirus disabilitato non genera errori, ma significa che i caricamenti di file da parte degli utenti non vengono analizzati. Tali caricamenti includono:

* **Suite di test** caricate dagli amministratori della comunità.
* **Proprietà di configurazione** a tutti i livelli (dominio, organizzazione, sistema, dichiarazione) di tipo `binary`.
* **Caricamenti degli amministratori**, come risorse della comunità e di sistema, badge e archivi di dati.
* **Input delle sessioni di test** per i passi `interact` che sono caricamenti di file.

Considerando che l'istanza è in **modalità di produzione**, si presume che gli utenti finali accedano a Test Bed. A seconda della configurazione dei test, l'istanza potrebbe essere vulnerabile a file dannosi caricati dagli utenti non amministratori che non verrebbero rilevati.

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
