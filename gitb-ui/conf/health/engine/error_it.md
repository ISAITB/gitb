Le comunicazioni del motore di test **non funzionano correttamente**. Ciò significa che i componenti `gitb-ui` e `gitb-srv` non riescono a comunicare tra loro. I test eseguiti e gli errori segnalati sono elencati di seguito.

**Test 1:** Accesso da `gitb-ui` a `gitb-srv` - **%s**
```
%s
```

**Test 2:** Accesso da `gitb-srv` a `gitb-ui` (aggiornamenti dello stato delle sessioni) - **%s**
```
%s
```

**Test 3:** Accesso da `gitb-srv` a `gitb-ui` (ricerca delle risorse) - **%s**
```
%s
```

#### Qual è l'impatto?

Se la comunicazione tra `gitb-ui` e `gitb-srv` non funziona, ciò significa che:
* Gli utenti non potranno **avviare sessioni di test**.
* Gli amministratori non potranno **visualizzare le definizioni dei casi di test**.

#### Come risolvere il problema?

Per risolvere il problema, seguire in sequenza questi passaggi:
1. Assicurarsi che `gitb-srv` sia in esecuzione.
2. Nel caso sia stato impostato un [contesto radice personalizzato](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   per `gitb-ui` tramite la variabile `WEB_CONTEXT_ROOT`, assicurarsi che il `REPOSITORY_ROOT_URL` di `gitb-srv` sia impostato di conseguenza. Attualmente sono impostati rispettivamente come `%s` e `%s`.
3. Assicurarsi che le variabili `HMAC_KEY` di `gitb-ui` e `gitb-srv` corrispondano. Attualmente %s.
4. Verificare la configurazione della rete interna per assicurarsi che nulla blocchi l'accesso tra `gitb-ui` e `gitb-srv`.

Per maggiori informazioni si può consultare la [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
