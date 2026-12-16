Il servizio di marcatura temporale attendibile è abilitato ma non funziona correttamente. La verifica del servizio ha segnalato il seguente errore:
```
%1$s
```

#### Qual è l'impatto?

Un servizio di marcatura temporale attendibile abilitato ma non funzionante fa sì che i rapporti PDF configurati per includere firme digitali vengano generati **senza marcatura temporale attendibile** nelle firme. Ciò significa anche che i dati di validazione a lungo termine (se è impostato `SIGNATURE_LT_ENABLED`) non possono essere aggiunti a tali firme. Ciò riguarda:

* I rapporti e i certificati di conformità.
* I rapporti dei casi di test e dei passi di test.

Finché il problema persiste, non vi sarà alcun impatto sull'esecuzione dei test, sulle altre azioni amministrative o sulla generazione dei rapporti PDF. Ogni richiesta di marcatura temporale non riuscita viene registrata come avviso dal componente `gitb-ui`.

#### Come risolvere il problema?

Il servizio di marcatura temporale attendibile è abilitato perché la variabile d'ambiente `TSA_SERVER_ENABLED` è impostata a `true`.
Una soluzione temporanea rapida consiste nell'impostarla a `false`, così da disattivare temporaneamente le richieste di marcatura temporale (i rapporti verranno quindi firmati anche senza marcature temporali).

Per risolvere il problema in modo completo, occorre però verificare perché il servizio configurato non è accessibile dal componente `gitb-ui` o non accetta le sue richieste. Il servizio è attualmente configurato come segue (tutte le impostazioni sono variabili d'ambiente del componente `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Verificare che questo indirizzo sia corretto e raggiungibile da `gitb-ui` (tenendo conto di eventuali proxy configurati).
* `TSA_SERVER_TIMEOUT`: %3$s secondi. È il tempo massimo di attesa per il servizio (per la connessione e per la risposta). Aumentarlo se il servizio risponde lentamente.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Se il servizio richiede l'autenticazione, impostare questo valore a `true` e fornire le credenziali (autenticazione HTTP basic) tramite `TSA_SERVER_USERNAME` e `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Se il servizio richiede una specifica politica di marcatura temporale, indicarne qui l'identificatore di oggetto (ad esempio `1.2.3.4`). Altrimenti lasciare vuoto il campo.

Per ulteriori informazioni sulla configurazione è possibile consultare anche la [sezione sulle marcature temporali](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
della [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
