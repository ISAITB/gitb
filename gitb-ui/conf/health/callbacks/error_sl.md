Povratni klici testnega pogona **ne delujejo pravilno**. Preverjanje testnega pogona `gitb-srv` je javilo naslednjo napako:
```
%s
```

#### Kakšen je vpliv?

Dokler komponenta `gitb-srv` ne deluje:
* Uporabniki **ne bodo mogli zagnati testnih sej**.
* Skrbniki **ne bodo mogli pregledovati definicij testnih primerov**.

#### Kako to odpraviti?

Za rešitev težave izvedite naslednje korake po vrstnem redu:
1. Prepričajte se, da `gitb-srv` deluje.
2. Preverite notranjo omrežno nastavitev in zagotovite, da nič ne blokira dostopa med `gitb-ui` in `gitb-srv`.

Več informacij najdete v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
