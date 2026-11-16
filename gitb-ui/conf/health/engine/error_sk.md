Komunikácia testovacieho nástroja **nefunguje správne**. To znamená, že komponenty `gitb-ui` a `gitb-srv` spolu nedokážu
komunikovať. Vykonané testy a nahlásené chyby sú uvedené nižšie.

**Test 1:** Prístup z `gitb-ui` do `gitb-srv` - **%s**
```
%s
```

**Test 2:** Prístup z `gitb-srv` do `gitb-ui` (aktualizácie stavu relácie) - **%s**
```
%s
```

**Test 3:** Prístup z `gitb-srv` do `gitb-ui` (vyhľadanie zdroja) - **%s**
```
%s
```

#### Aký je dopad?

Ak komunikácia medzi `gitb-ui` a `gitb-srv` nefunguje, znamená to, že:
* Používatelia nebudú môcť **spúšťať testovacie relácie**.
* Správcovia nebudú môcť **zobrazovať definície testovacích prípadov**.

#### Ako to opraviť?

Na vyriešenie tohto problému postupujte podľa nasledujúcich krokov v uvedenom poradí:
1. Uistite sa, že `gitb-srv` beží.
2. Ak ste pre `gitb-ui` nastavili [vlastný koreň kontextu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   pomocou premennej `WEB_CONTEXT_ROOT`, uistite sa, že `REPOSITORY_ROOT_URL` komponentu `gitb-srv` je
   nastavená zodpovedajúco. Tieto hodnoty sú momentálne nastavené na `%s` a `%s`.
3. Uistite sa, že premenné `HMAC_KEY` komponentov `gitb-ui` a `gitb-srv` sa zhodujú. Momentálne %s.
4. Skontrolujte svoje interné sieťové nastavenie a uistite sa, že nič neblokuje prístup medzi `gitb-ui` a `gitb-srv`.

Ďalšie informácie nájdete v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
