Le richiamate al motore di test **non funzionano correttamente**. La verifica del motore di test `gitb-srv` ha segnalato il seguente errore:
```
%s
```

#### Qual è l'impatto?

Mentre il componente `gitb-srv` non è in funzione:
* Gli utenti non potranno **avviare sessioni di test**.
* Gli amministratori non potranno **visualizzare le definizioni dei casi di test**.

#### Come risolvere il problema?

Per risolvere il problema, seguire in sequenza questi passaggi:
1. Assicurarsi che `gitb-srv` sia in esecuzione.
2. Verificare la configurazione della rete interna per assicurarsi che nulla blocchi l'accesso tra `gitb-ui` e `gitb-srv`.

Per maggiori informazioni si può consultare la [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
