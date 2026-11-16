Testmootori tagasikutsed **ei tööta õigesti**. Testmootori `gitb-srv` kontroll teatas järgmisest veast:
```
%s
```

#### Milline on mõju?

Kui komponent `gitb-srv` ei tööta:
* Kasutajad ei saa **testsessioone käivitada**.
* Administraatorid ei saa **testjuhtumi definitsioone vaadata**.

#### Kuidas seda lahendada?

Probleemi lahendamiseks tehke järgmised sammud järjest:
1. Veenduge, et `gitb-srv` töötab.
2. Kontrollige oma sisemist võrguseadistust, et miski ei blokeeriks ühendust komponentide `gitb-ui` ja `gitb-srv` vahel.

Lisateavet leiate [tootmispaigalduse juhendist](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
