Komunikácia používateľského rozhrania je **oneskorená**. To znamená, že komponent `gitb-ui` dokáže otvoriť
spojenie so serverovými udalosťami (server-sent events) s jeho frontendom (bežiacim v prehliadači používateľa), ale udalosti, ktoré odosiela, sa
nedoručujú okamžite.

#### Aký je dopad?

Aktualizácie z bežiacich testovacích relácií (napr. priebeh testovacieho kroku alebo požiadavky na vstup od používateľa) dorazia do používateľského
rozhrania neskoro alebo vo vlnách. Pri interaktívnom vykonávaní testov cez používateľské rozhranie sa môže zdať, že test visí alebo
postupuje s veľkým oneskorením. Testy je stále možné vykonávať aj bez tejto komunikácie:
* Cez používateľské rozhranie výberom spustenia testov **na pozadí**.
* Cez **REST API** (ak je povolené).

#### Ako to opraviť?

Zvyčajne ide o **reverzný proxy server** (alebo iný sieťový komponent) medzi používateľmi a komponentom `gitb-ui`,
ktorý ukladá odpovede do vyrovnávacej pamäte. Musíte vypnúť ukladanie odpovedí do vyrovnávacej pamäte pre cesty služby Test Bed, napríklad:
* Pre **nginx** nastavte `proxy_buffering off;` (Test Bed odosiela aj hlavičku odpovede `X-Accel-Buffering: no`, ktorá
  predvolene vypína ukladanie do vyrovnávacej pamäte pre nginx, pokiaľ nie je proxy nakonfigurovaný tak, aby ju ignoroval cez `proxy_ignore_headers`).
* Pre **Apache HTTP Server** použite `flushpackets=on` v definícii `ProxyPass`.
* Pre **HAProxy** nepoužívajte `option http-buffer-request` a uistite sa, že sa na odpovede `text/event-stream`
  neuplatňuje kompresia.
* Pre **kontrolery Kubernetes ingress** použite ekvivalentné anotácie na vypnutie ukladania proxy do vyrovnávacej pamäte.

Uistite sa tiež, že kompresia (napr. gzip) uplatňovaná proxy serverom nie je povolená pre odpovede `text/event-stream`.

Ďalšie informácie nájdete v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), konkrétne v sekcii o
[konfigurácii reverzného proxy servera](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
