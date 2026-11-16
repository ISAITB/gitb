Il servizio di marcatura temporale attendibile è **abilitato** e **funziona**, ma le marcature temporali che fornisce **non includono il certificato del servizio**. Test Bed è inoltre configurato per includere dati di validazione a lungo termine nelle firme PDF (la variabile d'ambiente `SIGNATURE_LT_ENABLED` è impostata a `true`).

#### Qual è l'impatto?

I dati di validazione a lungo termine (certificati e informazioni di revoca, che producono firme del livello **B-LT** della PAdES baseline) vengono raccolti anche per il certificato del servizio che ha emesso la marcatura temporale attendibile. Poiché il servizio non fornisce il proprio certificato, **non è possibile aggiungere dati di validazione per la marcatura temporale**. I rapporti PDF configurati per includere firme digitali continueranno a essere generati e firmati, con una marcatura temporale attendibile e con i dati di validazione del certificato di firma. Tuttavia, i validatori che non riescono a recuperare altrimenti il certificato del servizio di marcatura temporale potrebbero non essere in grado di verificare la marcatura. Le firme digitali sono facoltative, quindi ciò non influisce in alcun modo sul funzionamento di Test Bed.

#### Come risolvere il problema?

Le richieste di marcatura temporale chiedono sempre al servizio di includere il proprio certificato, quindi si tratta di una scelta del servizio che si utilizza. Occorre utilizzare un servizio che includa il proprio certificato nelle marcature temporali che emette oppure, se i dati di validazione a lungo termine non sono necessari, impostare `SIGNATURE_LT_ENABLED` a `false`. Il servizio è attualmente configurato come segue (tutte le impostazioni sono variabili d'ambiente del componente `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s secondi
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Per ulteriori informazioni sulla configurazione è possibile consultare anche la [sezione sulle marcature temporali](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
della [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
