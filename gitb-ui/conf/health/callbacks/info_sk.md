Koncové body spätných volaní testovacieho nástroja sú **adresy localhost**. To znamená, že testovacie komponenty a testované systémy,
ktoré volajú testovací nástroj `gitb-srv`, to môžu robiť iba z toho istého hostiteľa, čo bude zvyčajne spôsobovať chyby, ak sa
takéto volania očakávajú. Ak sa priame volania testovacieho nástroja neočakávajú, nespôsobí to žiadne problémy.

Spätné volania testovacieho nástroja sa používajú v dvoch prípadoch:
* Keď testovacie prípady **prijímajú správy** od testovaných systémov.
* Keď sa používajú [vlastné rozširujúce služby](https://www.itb.ec.europa.eu/docs/services/latest/) a poskytujú vstup do 
  **záznamov testovacích relácií**.

Koncové body testovacieho nástroja zodpovedné za toto počúvajú pod `CALLBACK_ROOT_URL` definovanou ako premenná
komponentu `gitb-srv` (za predpokladu použitia Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Koreňová URL všetkých koncových bodov spätných volaní testovacieho nástroja.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Aktuálne nakonfigurovaná hodnota `CALLBACK_ROOT_URL` je `%s`.

Ak očakávate volania testovacieho nástroja, ako je opísané vyššie, uistite sa, že je táto adresa URL správne nakonfigurovaná. Upozorňujeme, že
to, či má byť testovací nástroj dostupný verejne alebo lokálne, závisí od vašich testovacích prípadov a od toho, ako k testovaciemu nástroju pristupujú
prípadné podporné testovacie služby. Ďalšie informácie nájdete v [sekcii o prístupovej adrese URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
