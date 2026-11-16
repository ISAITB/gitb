Servizio di test personalizzato (%s) con identificatore `%s`: **non funziona correttamente**. La verifica del servizio ha segnalato il seguente errore:
```
%s
```

#### Qual è l'impatto?

Se questo servizio di test è utilizzato attivamente nei casi di test come gestore dei relativi passi, tali passi genereranno errori. Per individuare dove è utilizzato questo servizio, cercare i passi %s che definiscono `$DOMAIN{%s}` come attributo `handler`.

#### Come risolvere il problema?

Per risolvere il problema:
1. Assicurarsi che il servizio sia raggiungibile all'indirizzo `%s`.
2. Assicurarsi che l'operazione `getModuleDefinition()` del servizio sia implementata.

Se questo servizio non è utilizzato nei test o si prevede che rimanga offline, è possibile impostarlo come **non monitorato**. Ciò può essere fatto quando si [modificano le informazioni del servizio](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Per maggiori informazioni sull'operazione `getModuleDefinition()` utilizzata per la verifica dello stato, consultare la [documentazione dei servizi di test GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
