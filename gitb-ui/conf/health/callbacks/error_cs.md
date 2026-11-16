Zpětná volání testovacího enginu **nefungují správně**. Kontrola komponenty `gitb-srv` ohlásila následující chybu:
```
%s
```

#### Jaký je dopad?

Dokud bude komponenta `gitb-srv` nedostupná:
* Uživatelé nebudou moci **spouštět testovací relace**.
* Správci nebudou moci **zobrazovat definice testovacích případů**.

#### Jak to opravit?

Pro vyřešení problému postupujte v následujícím pořadí:
1. Ověřte, že je `gitb-srv` spuštěn.
2. Zkontrolujte nastavení vnitřní sítě, abyste se ujistili, že nic nebrání přístupu mezi `gitb-ui` a `gitb-srv`.

Další informace najdete v [průvodci instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
