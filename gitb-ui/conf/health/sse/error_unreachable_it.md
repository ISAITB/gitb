Le comunicazioni dell'interfaccia utente **non funzionano correttamente**. Ciò significa che il componente `gitb-ui` non riesce a stabilire connessioni di server-sent events con il proprio frontend (in esecuzione nel browser dell'utente).

#### Qual è l'impatto?

Quando tali connessioni non possono essere stabilite, le sessioni di test non potranno essere avviate in modo interattivo tramite l'interfaccia utente (i test sembreranno bloccati e non procederanno mai). Si noti che, sebbene le sessioni di test non possano essere avviate in modo interattivo, è comunque possibile farlo:

* Tramite l'interfaccia utente, selezionando l'esecuzione dei test in **background**.
* Tramite l'**API REST** (se abilitata).

#### Come risolvere il problema?

I problemi di comunicazione dipendono in genere da una delle seguenti cause:
* **Variabili d'ambiente** errate nella configurazione di Test Bed relative all'esposizione del percorso pubblico.
* Un **reverse proxy** o un **firewall** configurato in modo errato, posto tra gli utenti che accedono a Test Bed e il componente `gitb-ui`.

A partire dalle **variabili d'ambiente**, occorre assicurarsi che il componente `gitb-ui` definisca correttamente:
* La variabile `TESTBED_HOME_LINK`, che definisce il percorso pubblico completo con cui gli utenti accedono a Test Bed. Attualmente è impostata a `%s`.
* La variabile `AUTHENTICATION_COOKIE_PATH`, che definisce il percorso a cui è associato il cookie di sessione degli utenti. Attualmente è impostata a `%s`.
* (Facoltativa) la variabile `WEB_CONTEXT_ROOT`, che definisce il contesto web interno del componente `gitb-ui`. Attualmente è impostata a `%s`.

In merito a tali variabili, assicurarsi che:
1. Tutte le variabili siano impostate ai valori attesi.
2. La variabile `TESTBED_HOME_LINK` termini con il valore di `AUTHENTICATION_COOKIE_PATH`.
3. Se si definisce un `WEB_CONTEXT_ROOT` e si [utilizza un reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   assicurarsi che il proxy mappi correttamente il percorso pubblico su quello interno.
4. Non vi siano barre finali superflue in nessuna di queste proprietà che le renderebbero incoerenti.

Se si è certi che queste variabili siano configurate correttamente, la causa residua sarebbe un **reverse proxy o un firewall configurato in modo errato**. Gli server-sent events sono semplici risposte HTTP di lunga durata (di tipo `text/event-stream`), quindi occorre assicurarsi che:
* Nessun proxy o firewall presente blocchi o termini le risposte HTTP di lunga durata (verificare eventuali timeout di lettura o di inattività del proxy, che dovrebbero essere impostati ad almeno alcuni minuti).
* Nessun proxy memorizzi in buffer o comprima le risposte di Test Bed (vedere le raccomandazioni per disabilitare il buffering del proxy).
* Il proxy inoltri il cookie di sessione degli utenti al componente `gitb-ui`.

Si noti che quando gli utenti aprono molte schede del browser di Test Bed tramite HTTP/1.1 semplice, i browser limitano il numero di connessioni per sito (in genere a 6), il che può causare ritardi. L'uso di **HTTP/2** sul reverse proxy evita questa limitazione. A seconda della configurazione, è possibile trovare anche errori pertinenti nella scheda di monitoraggio della rete del browser.

Per maggiori informazioni si può consultare la [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), e in particolare le sezioni sulla
[determinazione dell'URL di accesso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[preparazione della configurazione di base](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[configurazione di un reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) e
[configurazione del firewall](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
