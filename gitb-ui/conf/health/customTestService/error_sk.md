Vlastná služba %s s identifikátorom `%s` **nefunguje správne**. Kontrola služby nahlásila nasledujúcu chybu:
```
%s
```

#### Aký je dopad?

Ak sa táto testovacia služba aktívne používa v testovacích prípadoch ako obsluha príslušných testovacích krokov, tieto kroky skončia
zlyhaním. Na zistenie, kde sa táto služba používa, vyhľadajte kroky %s, ktoré definujú `$DOMAIN{%s}` ako atribút `handler`.

#### Ako to opraviť?

Na vyriešenie tohto problému:
1. Uistite sa, že služba je dostupná na adrese `%s`.
2. Uistite sa, že operácia `getModuleDefinition()` služby je implementovaná. 

Ak sa táto služba v testoch nepoužíva alebo sa očakáva, že bude offline, nastavte ju ako **nemonitorovanú**. Možno to urobiť
pri [úprave informácií o službe](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Ďalšie informácie o operácii `getModuleDefinition()` používanej na kontrolu stavu nájdete v
[dokumentácii testovacích služieb GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
