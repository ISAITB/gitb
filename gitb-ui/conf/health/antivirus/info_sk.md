Služba antivírusovej kontroly je momentálne **zakázaná**. Nepovažuje sa to za problém, keďže momentálne bežíte
vo **vývojovom režime**. Po povolení služba skontroluje všetky nahrávané súbory, napríklad:

* **Testovacie sady** nahrávané správcami komunity.
* **Konfiguračné vlastnosti** na všetkých úrovniach (doména, organizácia, systém, vyhlásenie) typu `binary`.
* **Nahrávania správcov**, napríklad zdroje komunity a systému, odznaky a archívy údajov.
* **Vstupy testovacích relácií** pre kroky `interact`, ktoré sú nahrávaním súborov. 

Inštancia Test Bed, ktorá je sprístupnená koncovým používateľom, by mala bežať v **produkčnom režime**. Pre produkčnú inštanciu
sa dôrazne odporúča, hoci to nie je povinné, povoliť službu antivírusovej kontroly.

#### Ako povoliť službu?

Služba antivírusovej kontroly sa spravuje cez premenné prostredia. Ak ju chcete povoliť, upravte konfiguráciu
komponentu `gitb-ui` takto (za predpokladu použitia Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nastavte na true na povolenie služby.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Adresa hostiteľa, na ktorej je služba antivírusovej kontroly dostupná pre gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Port, na ktorom služba antivírusovej kontroly počúva.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Ďalšie informácie nájdete v [sekcii o antivírusovej kontrole](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
