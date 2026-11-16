Služba antivírusovej kontroly je momentálne **zakázaná**. Vzhľadom na to, že bežíte v **produkčnom režime**,
sa to považuje za závažnú zraniteľnosť, ktorú treba riešiť. 

#### Aký je dopad?

Zakázaná služba antivírusovej kontroly nevyvoláva chyby, ale znamená, že súbory nahrávané používateľmi sa momentálne
nekontrolujú. Ide najmä o:

* **Testovacie sady** nahrávané správcami komunity.
* **Konfiguračné vlastnosti** na všetkých úrovniach (doména, organizácia, systém, vyhlásenie) typu `binary`.
* **Nahrávania správcov**, napríklad zdroje komunity a systému, odznaky a archívy údajov.
* **Vstupy testovacích relácií** pre kroky `interact`, ktoré sú nahrávaním súborov. 

Vzhľadom na to, že bežíte v **produkčnom režime**, predpokladá sa, že k vašej inštancii Test Bed pristupujú koncoví používatelia.
V závislosti od konfigurácie vašich testov by ste mohli byť zraniteľní voči škodlivým súborom nahraným používateľmi, ktorí nie sú správcami,
a ktoré zostanú neodhalené.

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
