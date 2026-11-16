Komunikacija uporabniškega vmesnika je **zakasnjena**. To pomeni, da komponenta `gitb-ui` lahko odpre
povezavo strežniško poslanih dogodkov (server-sent events) s svojim čelnim delom (ki se izvaja v uporabnikovem brskalniku), vendar
poslani dogodki niso dostavljeni takoj.

#### Kakšen je vpliv?

Posodobitve izvajajočih se testnih sej (npr. napredek korakov testa ali zahteve za vnos uporabnika) bodo v uporabniški vmesnik prispele
z zamudo ali v naletih. Ko se testi izvajajo interaktivno prek uporabniškega vmesnika, se lahko zdi, da se ustavijo ali
napredujejo z dolgimi zamudami. Upoštevajte, da je teste še vedno mogoče izvajati brez zanašanja na to komunikacijo:
* Prek uporabniškega vmesnika z izbiro zagona testov **v ozadju**.
* Prek vmesnika **REST API** (če je omogočen).

#### Kako to odpraviti?

To je običajno posledica **povratnega posrednika** (reverse proxy) ali druge omrežne komponente med uporabniki in komponento `gitb-ui`,
ki medpomni odgovore. Za poti orodja Test Bed morate onemogočiti medpomnjenje odgovorov, na primer:
* Za **nginx** nastavite `proxy_buffering off;` (Test Bed pošilja tudi glavo odgovora `X-Accel-Buffering: no`, ki
  privzeto izklopi medpomnjenje v nginx, razen če je posrednik konfiguriran, da jo prezre prek `proxy_ignore_headers`).
* Za **Apache HTTP Server** uporabite `flushpackets=on` v definiciji `ProxyPass`.
* Za **HAProxy** ne uporabljajte `option http-buffer-request` in zagotovite, da se odgovori `text/event-stream` ne stiskajo.
* Za **krmilnike vhoda Kubernetes** uporabite enakovredne anotacije za onemogočitev medpomnjenja posrednika.

Zagotovite tudi, da stiskanje (npr. gzip), ki ga uporablja posrednik, ni omogočeno za odgovore `text/event-stream`.

Več informacij najdete v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), zlasti v razdelku o
[konfiguraciji povratnega posrednika](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
