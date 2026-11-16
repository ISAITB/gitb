Il servizio di scansione antivirus è abilitato ma non funziona correttamente. La verifica del servizio ha segnalato il seguente errore:
```
%s
```

#### Qual è l'impatto?

Un servizio antivirus abilitato ma non funzionante farà **fallire** qualsiasi caricamento di file da parte degli utenti. Tali caricamenti includono:
* **Suite di test** caricate dagli amministratori della comunità.
* **Proprietà di configurazione** a tutti i livelli (dominio, organizzazione, sistema, dichiarazione) di tipo `binary`.
* **Caricamenti degli amministratori**, come risorse della comunità e di sistema, badge e archivi di dati.
* **Input delle sessioni di test** per i passi `interact` che sono caricamenti di file.

Le azioni che non comportano caricamenti di file continueranno a funzionare. Anche l'esecuzione delle sessioni di test che non richiedono caricamenti da parte degli utenti continuerà a funzionare.

#### Come risolvere il problema?

Il servizio antivirus è abilitato perché la variabile d'ambiente `ANTIVIRUS_SERVER_ENABLED` è impostata a `true`.
Una soluzione temporanea rapida consiste nell'impostarla a `false`, così da disattivare temporaneamente le scansioni antivirus.

Per risolvere il problema in modo completo, occorre però verificare perché il servizio configurato non è in linea o non è accessibile dal componente `gitb-ui`. La configurazione attuale (definita tramite variabili d'ambiente) è la seguente:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Assicurarsi che il servizio antivirus sia in esecuzione e accessibile a `gitb-ui` in base alle variabili d'ambiente fornite. È possibile consultare anche la [sezione sull'antivirus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
della [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
