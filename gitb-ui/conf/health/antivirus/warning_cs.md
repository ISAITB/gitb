Služba kontroly na viry je aktuálně **zakázána**. Vzhledem k tomu, že běžíte v **produkčním režimu**,
je to považováno za závažnou zranitelnost, kterou je třeba odstranit.

#### Jaký je dopad?

Zakázaná služba kontroly na viry sama o sobě nevyvolá chyby, znamená však, že nahrané soubory uživatelů aktuálně
nejsou kontrolovány. Mezi tato nahrání patří:

* **Testovací sady** nahrané správci komunity.
* **Konfigurační vlastnosti** na všech úrovních (doména, organizace, systém, prohlášení) typu `binary`.
* **Nahrání správců**, například zdroje komunity a systému, odznaky a datové archivy.
* **Vstupy testovacích relací** pro kroky `interact`, které jsou nahráním souboru.

Vzhledem k tomu, že běžíte v **produkčním režimu**, předpokládá se, že vaši instanci Test Bed používají koncoví uživatelé.
V závislosti na konfiguraci vašich testů můžete být zranitelní vůči škodlivým souborům nahraným uživateli, kteří
nejsou správci, a tyto soubory mohou zůstat nezjištěny.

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
