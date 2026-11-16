Komunikácia používateľského rozhrania nefunguje správne. To znamená, že komponent `gitb-ui` nedokáže
nadviazať spojenie so serverovými udalosťami (server-sent events) s jeho frontendom (bežiacim v prehliadači používateľa).

#### Aký je dopad?

Ak sa takéto spojenia nedajú nadviazať, testovacie relácie sa nebudú môcť spustiť pri interaktívnom vykonávaní cez
používateľské rozhranie (testy budú vyzerať, že visia a nikdy nepostúpia). Hoci testovacie relácie nemožno spúšťať
interaktívne, stále je to možné:

* Cez používateľské rozhranie výberom spustenia testov **na pozadí**.
* Cez **REST API** (ak je povolené).

#### Ako to opraviť?

Problémy s komunikáciou zvyčajne spôsobuje buď:
* Nesprávne nakonfigurované **premenné prostredia** v nastavení služby Test Bed týkajúce sa jej verejne vystavenej cesty.
* Nesprávne nakonfigurovaný **reverzný proxy server** alebo **firewall** medzi používateľmi pristupujúcimi k službe Test Bed a komponentom `gitb-ui`.

Začnite **premennými prostredia**. Musíte sa uistiť, že komponent `gitb-ui` správne definuje:
* Premennú `TESTBED_HOME_LINK`, ktorá definuje úplnú verejnú cestu, na ktorej používatelia pristupujú k službe Test Bed. Momentálne je nastavená 
  na `%s`.
* Premennú `AUTHENTICATION_COOKIE_PATH`, ktorá definuje cestu, ku ktorej je priradený súbor cookie relácie používateľov. Momentálne je 
  nastavená na `%s`.
* (Voliteľne) premennú `WEB_CONTEXT_ROOT`, ktorá definuje interný koreň webového kontextu komponentu `gitb-ui`. Momentálne je
  nastavená na `%s`.

V súvislosti s týmito premennými sa uistite, že:
1. Všetky premenné sú nastavené na hodnoty, ktoré očakávate.
2. Premenná `TESTBED_HOME_LINK` končí hodnotou `AUTHENTICATION_COOKIE_PATH`.
3. Ak definujete `WEB_CONTEXT_ROOT` a [používate reverzný proxy server](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   uistite sa, že proxy správne mapuje medzi verejnou a internou cestou.
4. V žiadnej z týchto vlastností nie sú nadbytočné koncové lomky, ktoré by ich robili nekonzistentnými.

Ak ste si istí, že tieto premenné sú správne nastavené, zostávajúcou príčinou by bol **nesprávne nakonfigurovaný reverzný proxy server
alebo firewall**. Serverové udalosti sú obyčajné dlhodobé odpovede HTTP (typu `text/event-stream`), preto sa musíte uistiť,
že:
* Žiadny proxy ani firewall neblokuje ani neukončuje dlhodobé odpovede HTTP (skontrolujte časové limity čítania alebo nečinnosti proxy,
  ktoré by mali byť nastavené aspoň na niekoľko minút).
* Žiadny proxy neukladá do vyrovnávacej pamäte ani nekomprimuje odpovede služby Test Bed (pozrite si odporúčania na vypnutie ukladania proxy do vyrovnávacej pamäte).
* Proxy odovzdáva súbor cookie relácie používateľov komponentu `gitb-ui`.

Upozorňujeme, že keď používatelia otvoria veľa kariet prehliadača so službou Test Bed cez obyčajný HTTP/1.1, prehliadače obmedzujú počet spojení
na jednu lokalitu (zvyčajne na 6), čo môže viesť k oneskoreniam. Použitím **HTTP/2** na vašom reverznom proxy serveri sa tomuto obmedzeniu vyhnete.
V závislosti od konfigurácie môžete príslušné chyby nájsť aj na karte monitorovania siete v prehliadači.

Ďalšie informácie nájdete v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), konkrétne v sekciách o
[určení prístupovej adresy URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[príprave základnej konfigurácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[konfigurácii reverzného proxy servera](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) a 
[konfigurácii firewallu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
