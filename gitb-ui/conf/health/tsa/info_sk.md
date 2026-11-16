Dôveryhodná služba časových pečiatok je momentálne **zakázaná**. Nie je to problém, pretože dôveryhodné časové pečiatky sú úplne voliteľné.

Povolením služby sa dôveryhodné časové pečiatky pridajú do všetkých vygenerovaných správ vo formáte PDF, vrátane:
* Správ a certifikátov zhody.
* Správ o testovacích prípadoch a testovacích krokoch.

Pri behu v **produkčnom režime** je dobrou praxou zahrnúť dôveryhodné časové pečiatky do vašich (voliteľných) podpisov. Upozorňujeme, že časové pečiatky a digitálne podpisy ako celok sú úplne voliteľné a ich vynechanie nijako neovplyvní prevádzku služby Test Bed.

#### Ako povoliť službu?

Dôveryhodná služba časových pečiatok sa spravuje cez premenné prostredia. Ak ju chcete povoliť, upravte konfiguráciu komponentu `gitb-ui` takto (za predpokladu použitia Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nastavte na true na povolenie služby.
     - TSA_SERVER_ENABLED = true
     # Adresa hostiteľa, na ktorej je služba časových pečiatok dostupná pre gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Voliteľné: maximálny čas (v sekundách) čakania na službu časových pečiatok (predvolene 30).
     - TSA_SERVER_TIMEOUT = 30
     # Voliteľné: nastavte na true, ak služba vyžaduje autentifikáciu (HTTP basic autentifikácia).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Voliteľné: identifikátor objektu politiky časových pečiatok, ak služba vyžaduje konkrétnu.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Vyžadované sú iba `TSA_SERVER_ENABLED` a `TSA_SERVER_URL`. Ostatné nastavenia sú voliteľné a potrebné len vtedy, ak ich vaša služba časových pečiatok vyžaduje.

Ďalšie informácie nájdete v [sekcii o časových pečiatkach](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
