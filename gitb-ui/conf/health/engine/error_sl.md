Komunikacija testnega pogona **ne deluje pravilno**. To pomeni, da komponenti `gitb-ui` in `gitb-srv` ne moreta
komunicirati med seboj. Izvedeni testi in prijavljene napake so navedeni spodaj.

**Test 1:** Dostop iz `gitb-ui` do `gitb-srv` - **%s**
```
%s
```

**Test 2:** Dostop iz `gitb-srv` do `gitb-ui` (posodobitve stanja sej) - **%s**
```
%s
```

**Test 3:** Dostop iz `gitb-srv` do `gitb-ui` (iskanje virov) - **%s**
```
%s
```

#### Kakšen je vpliv?

Če komunikacija med `gitb-ui` in `gitb-srv` ne deluje, to pomeni, da:
* Uporabniki **ne bodo mogli zagnati testnih sej**.
* Skrbniki **ne bodo mogli pregledovati definicij testnih primerov**.

#### Kako to odpraviti?

Za rešitev težave izvedite naslednje korake po vrstnem redu:
1. Prepričajte se, da `gitb-srv` deluje.
2. Če ste za `gitb-ui` prek spremenljivke `WEB_CONTEXT_ROOT` nastavili [koren konteksta po meri](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui),
   zagotovite, da je `REPOSITORY_ROOT_URL` komponente `gitb-srv` nastavljen skladno z njim. Trenutno sta nastavljena
   na `%s` oziroma `%s`.
3. Zagotovite, da se spremenljivki `HMAC_KEY` za `gitb-ui` in `gitb-srv` ujemata. Trenutno %s.
4. Preverite notranjo omrežno nastavitev in zagotovite, da nič ne blokira dostopa med `gitb-ui` in `gitb-srv`.

Več informacij najdete v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
