Dôveryhodná služba časových pečiatok je momentálne **zakázaná**, ale Test Bed je nakonfigurovaný tak, aby do podpisov PDF zahrnul údaje na dlhodobú validáciu (premenná prostredia `SIGNATURE_LT_ENABLED` je nastavená na `true`).

#### Aký je dopad?

Údaje na dlhodobú validáciu (certifikáty a informácie o zrušení, výsledkom sú podpisy na úrovni PAdES **B-LT**) možno pridať iba k podpisom, ktoré obsahujú dôveryhodnú časovú pečiatku. Keďže nie je povolená žiadna služba časových pečiatok, nakonfigurovaná úroveň B-LT **nebude dosiahnutá**. Správy vo formáte PDF nakonfigurované s digitálnymi podpismi budú stále vygenerované a podpísané, ale iba na základnej úrovni **B-B** a bez akýchkoľvek údajov na validáciu. Digitálne podpisy sú voliteľné, takže to nijako neovplyvní prevádzku služby Test Bed.

#### Ako to opraviť?

Buď povoľte dôveryhodnú službu časových pečiatok, alebo ak údaje na dlhodobú validáciu nie sú potrebné, nastavte `SIGNATURE_LT_ENABLED` na `false`. Dôveryhodná služba časových pečiatok sa spravuje cez premenné prostredia. Ak ju chcete povoliť, upravte konfiguráciu komponentu `gitb-ui` takto (za predpokladu použitia Docker Compose):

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
