Komunikace testovacího enginu **nefunguje správně**. To znamená, že komponenty `gitb-ui` a `gitb-srv` spolu
nemohou komunikovat. Provedené testy a ohlášené chyby jsou uvedeny níže.

**Test 1:** Přístup z `gitb-ui` do `gitb-srv` - **%s**
```
%s
```

**Test 2:** Přístup z `gitb-srv` do `gitb-ui` (aktualizace stavu relace) - **%s**
```
%s
```

**Test 3:** Přístup z `gitb-srv` do `gitb-ui` (vyhledávání zdrojů) - **%s**
```
%s
```

#### Jaký je dopad?

Pokud je komunikace mezi `gitb-ui` a `gitb-srv` přerušena, znamená to, že:
* Uživatelé nebudou moci **spouštět testovací relace**.
* Správci nebudou moci **zobrazovat definice testovacích případů**.

#### Jak to opravit?

Pro vyřešení problému postupujte v následujícím pořadí:
1. Ověřte, že je `gitb-srv` spuštěn.
2. Pokud jste pro `gitb-ui` nastavili [vlastní kořenový kontext](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   pomocí proměnné `WEB_CONTEXT_ROOT`, ověřte, že je odpovídajícím způsobem nastavena proměnná `REPOSITORY_ROOT_URL`
   v `gitb-srv`. Tyto proměnné jsou aktuálně nastaveny jako `%s` a `%s`.
3. Ověřte, že se proměnné `HMAC_KEY` pro `gitb-ui` a `gitb-srv` shodují. Aktuálně se %s.
4. Zkontrolujte nastavení vnitřní sítě, abyste se ujistili, že nic nebrání přístupu mezi `gitb-ui` a `gitb-srv`.

Další informace najdete v [průvodci instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
