Il servizio di marcatura temporale attendibile è attualmente **disabilitato**. Non si tratta di un problema, poiché le marcature temporali sono del tutto facoltative.

Abilitando il servizio, tutti i rapporti PDF generati includeranno una marcatura temporale, tra cui:
* I rapporti e i certificati di conformità.
* I rapporti dei casi di test e dei passi di test.

Quando si opera in **modalità di produzione**, è buona pratica includere le marcature temporali come parte delle firme (facoltative). Si noti che le marcature temporali, come l'intero sistema di firme digitali, sono del tutto facoltative e ometterle non influisce in alcun modo sul funzionamento di Test Bed.

#### Come abilitare il servizio?

Il servizio di marcatura temporale attendibile è gestito tramite variabili d'ambiente. Per abilitare il servizio occorre adattare la configurazione del componente `gitb-ui` come segue (supponendo l'uso di Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Impostare a true per abilitare il servizio.
     - TSA_SERVER_ENABLED = true
     # L'indirizzo host al quale il servizio di marcatura temporale è raggiungibile da gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Facoltativo: il tempo massimo (in secondi) di attesa per il servizio di marcatura temporale (30 per impostazione predefinita).
     - TSA_SERVER_TIMEOUT = 30
     # Facoltativo: impostare a true se il servizio di marcatura temporale richiede l'autenticazione (autenticazione HTTP basic).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Facoltativo: l'identificatore di oggetto della politica di marcatura temporale da richiedere, se il servizio ne richiede una specifica.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Sono obbligatori solo `TSA_SERVER_ENABLED` e `TSA_SERVER_URL`. Le altre impostazioni sono facoltative e necessarie solo se il servizio di marcatura temporale le richiede.

Ulteriori informazioni sono disponibili nella [sezione sulle marcature temporali](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
della [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
