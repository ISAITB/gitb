Dôveryhodná služba časových pečiatok je povolená, ale nefunguje správne. Kontrola služby nahlásila nasledujúcu chybu:
```
%1$s
```

#### Aký je dopad?

Povolená, ale nefunkčná dôveryhodná služba časových pečiatok znamená, že správy vo formáte PDF nakonfigurované tak, aby obsahovali digitálne podpisy, budú vytvorené **bez dôveryhodnej časovej pečiatky** vo svojich podpisoch. To tiež znamená, že k týmto podpisom nie je možné pridať údaje na dlhodobú validáciu (ak je nastavené `SIGNATURE_LT_ENABLED`). Týka sa to:

* Správ a certifikátov zhody.
* Správ o testovacích prípadoch a testovacích krokoch.

Kým tento problém pretrváva, nebude to mať vplyv na vykonávanie testov, na ostatné administratívne úkony ani na generovanie PDF správ.
Každá neúspešná žiadosť o časovú pečiatku je komponentom `gitb-ui` zaznamenaná ako varovanie.

#### Ako to opraviť?

Dôveryhodná služba časových pečiatok je povolená, pretože premenná prostredia `TSA_SERVER_ENABLED` je nastavená na `true`.
Rýchlym dočasným riešením je nastaviť ju na `false`, čím sa žiadosti o časové pečiatky dočasne vypnú (správy sa potom budú podpisovať aj bez časových pečiatok).

Na úplné vyriešenie však musíte zistiť, prečo nakonfigurovaná služba nie je komponentu `gitb-ui` dostupná alebo neprijíma jeho žiadosti. Služba je aktuálne nakonfigurovaná takto (všetky nastavenia sú premenné prostredia komponentu `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Skontrolujte, či je táto adresa správna a dostupná pre `gitb-ui` (vrátane prípadného proxy servera).
* `TSA_SERVER_TIMEOUT`: %3$s sekúnd. Maximálny čas čakania na službu (na pripojenie aj na odpoveď). Zvýšte ho, ak služba odpovedá pomaly.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Ak služba vyžaduje autentifikáciu, nastavte to na `true` a zadajte prihlasovacie údaje (HTTP basic autentifikácia) v `TSA_SERVER_USERNAME` a `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Ak služba vyžaduje konkrétnu politiku časových pečiatok, nastavte tu jej identifikátor objektu (napr. `1.2.3.4`). Inak ponechajte prázdne.

Ďalšie informácie o nastavení nájdete aj v [sekcii o časových pečiatkach](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
