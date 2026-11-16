Služba kontroly na viry je povolena, ale nefunguje správně. Kontrola služby ohlásila následující chybu:
```
%s
```

#### Jaký je dopad?

Povolená, ale nefunkční služba kontroly na viry způsobí, že **selžou** všechna nahrání souborů uživateli. Mezi tato nahrání patří:
* **Testovací sady** nahrané správci komunity.
* **Konfigurační vlastnosti** na všech úrovních (doména, organizace, systém, prohlášení) typu `binary`.
* **Nahrání správců**, například zdroje komunity a systému, odznaky a datové archivy.
* **Vstupy testovacích relací** pro kroky `interact`, které jsou nahráním souboru.

Akce, které nezahrnují nahrávání souborů, budou nadále fungovat. Provádění testovacích relací, které nevyžadují nahrání
od uživatelů, bude také fungovat.

#### Jak to opravit?

Služba kontroly na viry je povolena, protože proměnná prostředí `ANTIVIRUS_SERVER_ENABLED` je nastavena na `true`.
Rychlým řešením je nastavit ji na `false`, čímž se kontroly na viry dočasně deaktivují.

Pro trvalé vyřešení problému však zjistěte, proč nakonfigurovaná služba není dostupná nebo není přístupná
komponentě `gitb-ui`. Aktuální konfigurace (definovaná proměnnými prostředí) je následující:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Ověřte, že je vaše služba kontroly na viry spuštěna a přístupná komponentě `gitb-ui` podle výše uvedených proměnných
prostředí. Můžete také nahlédnout do [části o kontrole na viry](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[průvodce instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
