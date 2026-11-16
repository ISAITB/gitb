Spätné volania testovacieho nástroja **nefungujú správne**. Kontrola testovacieho nástroja `gitb-srv` nahlásila nasledujúcu chybu:
```
%s
```

#### Aký je dopad?

Kým komponent `gitb-srv` nie je v prevádzke:
* Používatelia nebudú môcť **spúšťať testovacie relácie**.
* Správcovia nebudú môcť **zobrazovať definície testovacích prípadov**.

#### Ako to opraviť?

Na vyriešenie tohto problému postupujte podľa nasledujúcich krokov v uvedenom poradí:
1. Uistite sa, že `gitb-srv` beží.
2. Skontrolujte svoje interné sieťové nastavenie a uistite sa, že nič neblokuje prístup medzi `gitb-ui` a `gitb-srv`.

Ďalšie informácie nájdete v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
