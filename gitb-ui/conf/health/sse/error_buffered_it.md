Le comunicazioni dell'interfaccia utente sono **in ritardo**. Ciò significa che il componente `gitb-ui` è in grado di aprire una connessione di server-sent events con il proprio frontend (in esecuzione nel browser dell'utente), ma gli eventi inviati non vengono consegnati immediatamente.

#### Qual è l'impatto?

Gli aggiornamenti provenienti dalle sessioni di test in esecuzione (ad esempio l'avanzamento dei passi di test o le richieste di input dell'utente) raggiungeranno l'interfaccia utente in ritardo o a raffiche. Quando i test sono eseguiti in modo interattivo tramite l'interfaccia utente, possono sembrare bloccati o procedere con lunghi ritardi. Si noti che è comunque possibile eseguire i test senza fare affidamento su questa comunicazione:
* Tramite l'interfaccia utente, selezionando l'esecuzione dei test in **background**.
* Tramite l'**API REST** (se abilitata).

#### Come risolvere il problema?

Ciò dipende in genere da un **reverse proxy** (o da un altro componente di rete) posto tra gli utenti e il componente `gitb-ui`, che memorizza in buffer le risposte. È necessario disabilitare il buffering delle risposte per i percorsi di Test Bed, ad esempio:
* Per **nginx**, impostare `proxy_buffering off;` (Test Bed invia anche un'intestazione di risposta `X-Accel-Buffering: no` che disattiva il buffering per nginx per impostazione predefinita, a meno che il proxy non sia configurato per ignorarla tramite `proxy_ignore_headers`).
* Per **Apache HTTP Server**, utilizzare `flushpackets=on` nella definizione di `ProxyPass`.
* Per **HAProxy**, non utilizzare `option http-buffer-request` e assicurarsi che non venga applicata alcuna compressione alle risposte `text/event-stream`.
* Per i **controller ingress di Kubernetes**, applicare le annotazioni equivalenti per disabilitare il buffering del proxy.

Assicurarsi inoltre che l'eventuale compressione (ad esempio gzip) applicata dal proxy non sia abilitata per le risposte `text/event-stream`.

Per maggiori informazioni si può consultare la [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), in particolare la sezione sulla [configurazione di un reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
