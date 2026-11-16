Il servizio di marcatura temporale attendibile è attualmente **disabilitato**, ma Test Bed è configurato per includere dati di validazione a lungo termine nelle firme PDF (la variabile d'ambiente `SIGNATURE_LT_ENABLED` è impostata a `true`).

#### Qual è l'impatto?

I dati di validazione a lungo termine (certificati e informazioni di revoca, che producono firme del livello **B-LT** della PAdES baseline) possono essere aggiunti solo alle firme che includono una marcatura temporale attendibile. Poiché non è abilitato alcun servizio di marcatura temporale, il livello B-LT configurato **non sarà raggiunto**. I rapporti PDF configurati per includere firme digitali continueranno a essere generati e firmati, ma solo con il livello base **B-B** e senza dati di validazione. Le firme digitali sono facoltative, quindi ciò non influisce in alcun modo sul funzionamento di Test Bed.

#### Come risolvere il problema?

È possibile abilitare il servizio di marcatura temporale attendibile oppure, se i dati di validazione a lungo termine non sono necessari, impostare `SIGNATURE_LT_ENABLED` a `false`. Il servizio di marcatura temporale attendibile è gestito tramite variabili d'ambiente. Per abilitarlo, adattare la configurazione del componente `gitb-ui` come segue (supponendo l'uso di Docker Compose):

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
