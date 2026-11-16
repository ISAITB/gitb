Služba antivírusovej kontroly je povolená, ale nefunguje správne. Kontrola služby nahlásila nasledujúcu chybu:
```
%s
```

#### Aký je dopad?

Povolená, ale nefunkčná služba antivírusovej kontroly spôsobí, že akékoľvek nahrávanie súborov používateľmi **zlyhá**. Ide najmä o:
* **Testovacie sady** nahrávané správcami komunity.
* **Konfiguračné vlastnosti** na všetkých úrovniach (doména, organizácia, systém, vyhlásenie) typu `binary`.
* **Nahrávania správcov**, napríklad zdroje komunity a systému, odznaky a archívy údajov.
* **Vstupy testovacích relácií** pre kroky `interact`, ktoré sú nahrávaním súborov. 

Akcie, ktoré nezahŕňajú nahrávanie súborov, budú naďalej fungovať. Fungovať bude aj vykonávanie testovacích relácií,
ktoré nevyžadujú nahrávanie od používateľov.

#### Ako to opraviť?

Služba antivírusovej kontroly je povolená, pretože premenná prostredia `ANTIVIRUS_SERVER_ENABLED` je nastavená na `true`.
Rýchle dočasné riešenie je nastaviť ju na `false`, čím sa antivírusové kontroly dočasne vypnú.

Na úplné vyriešenie však musíte zistiť, prečo nakonfigurovaná služba nie je v prevádzke alebo nie je dostupná
pre komponent `gitb-ui`. Aktuálna konfigurácia (definovaná cez premenné prostredia) je nasledujúca:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Uistite sa, že vaša antivírusová služba beží a že je pre `gitb-ui` dostupná podľa zadaných premenných prostredia.
Pozrite si aj [sekciu o antivírusovej kontrole](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
