Služba e-mailu (SMTP) je povolená, ale nefunguje správne. Kontrola služby nahlásila nasledujúcu chybu:
```
%s
```

#### Aký je dopad?

Operácie služby Test Bed budú naďalej fungovať bez ohľadu na to, či odosielanie súvisiacich e-mailov zlyhá. Existujú však 
prípady, v ktorých to môže spôsobiť problémy:

* E-maily pre správcov, napríklad upozornenia na samoregistráciu a pripomienky vstupu do testovacej relácie, sa neodošlú.
* Ak je kontaktovanie podpory povolené (momentálne **%s**), používatelia dostanú chyby pri odosielaní kontaktného formulára.   

#### Ako to opraviť?

Prejdite na [obrazovku správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) a opravte aktuálne nastavenia e-mailu. E-maily možno ako dočasné riešenie
aj zakázať. V takom prípade sa upozornenia nebudú odosielať a používatelia už neuvidia odkaz
**Kontaktovať podporu**.
