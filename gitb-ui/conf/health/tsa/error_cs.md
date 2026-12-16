Služba důvěryhodných časových razítek je povolena, ale nefunguje správně. Kontrola služby ohlásila následující chybu:
```
%1$s
```

#### Jaký je dopad?

Povolená, ale nefunkční služba důvěryhodných časových razítek znamená, že PDF sestavy nakonfigurované tak, aby obsahovaly digitální podpisy, budou vytvořeny **bez důvěryhodného časového razítka** ve svých podpisech. To také znamená, že k těmto podpisům nelze přidat data pro dlouhodobé ověřování (pokud je nastaveno `SIGNATURE_LT_ENABLED`). Dotýká se to:

* Sestav a certifikátů shody.
* Sestav testovacích případů a kroků testů.

Dokud tento problém přetrvává, nebude to mít vliv na provádění testů, na jiné administrativní úkony ani na generování PDF sestav.
Každý neúspěšný požadavek na časové razítko je komponentou `gitb-ui` zaznamenán jako varování.

#### Jak to opravit?

Služba důvěryhodných časových razítek je povolena, protože proměnná prostředí `TSA_SERVER_ENABLED` je nastavena na `true`.
Rychlým řešením je nastavit ji na `false`, čímž se dočasně vypnou žádosti o časová razítka (sestavy pak budou podepisovány také bez časových razítek).

Pro úplné vyřešení však zjistěte, proč nakonfigurovaná služba není komponentě `gitb-ui` dostupná nebo nepřijímá její žádosti. Služba je aktuálně nakonfigurována takto (všechna nastavení jsou proměnné prostředí komponenty `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Ověřte, že je tato adresa správná a dostupná pro `gitb-ui` (včetně případného proxy serveru).
* `TSA_SERVER_TIMEOUT`: %3$s sekund. Maximální doba čekání na službu (na připojení i na odpověď). Zvyšte ji, pokud služba odpovídá pomalu.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Pokud služba vyžaduje ověření, nastavte na `true` a zadejte přihlašovací údaje (HTTP basic autentizace) v `TSA_SERVER_USERNAME` a `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Pokud služba vyžaduje konkrétní politiku časových razítek, nastavte zde její identifikátor objektu (např. `1.2.3.4`). Jinak ponechte prázdné.

Další informace o nastavení naleznete v [části o časových razítkách](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[průvodce instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
