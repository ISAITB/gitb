Služba kontroly na viry je aktuálně **zakázána**. Není to považováno za problém, protože běžíte v **vývojovém režimu**. Po povolení bude služba kontrolovat všechna nahrání souborů, například:

* **Testovací sady** nahrané správci komunity.
* **Konfigurační vlastnosti** na všech úrovních (doména, organizace, systém, prohlášení) typu `binary`.
* **Nahrání správců**, například zdroje komunity a systému, odznaky a datové archivy.
* **Vstupy testovacích relací** pro kroky `interact`, které jsou nahráním souboru.

Instance Test Bed, která je zpřístupněna koncovým uživatelům, by měla běžet v **produkčním režimu**. Pro produkční instanci
se důrazně doporučuje (i když není povinné) povolit kontrolu na viry.

#### Jak službu povolit?

Služba kontroly na viry se spravuje pomocí proměnných prostředí. Chcete-li službu povolit, upravte konfiguraci
komponenty `gitb-ui` takto (za předpokladu použití Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nastavte na true pro povolení služby.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Adresa hostitele, na které je služba kontroly na viry dostupná pro gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Port, na kterém služba kontroly na viry naslouchá.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Další informace najdete v [části o kontrole na viry](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[průvodce instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
