Spätné volania z [vlastných testovacích služieb](https://www.itb.ec.europa.eu/docs/services/latest/) sú **povolené** a **kľúče API** sú **voliteľné**. Tieto spätné volania sa vykonávajú počas testovacích relácií, aby:

- Upozornili testovací engine na dokončenie čakajúcich krokov `receive` (alebo krokov `interact` obsluhovaných handlerom).
- Odoslali správy, ktoré sa pridajú do **logu testovacej relácie**.

Aktuálna konfigurácia znamená, že:

- REST spätné volania sú %s.
- SOAP spätné volania sú %s.
- Testovacie služby môžu v HTTP hlavičke `ITB-API-KEY` poslať svoj kľúč API pri vykonávaní spätných volaní. Ak je kľúč API poskytnutý, overí sa a spätné volanie sa odmietne, ak je neplatný. Ak kľúč API poskytnutý nie je, spätné volanie je stále akceptované.

Ide o **prechodnú fázu**, ktorá umožní postupne aktualizovať existujúce testovacie služby, aby poskytovali svoj kľúč API.

#### Aký je dopad?

Kým sú kľúče API voliteľné, externá služba môže odoslať oznámenie pre ľubovoľnú aktívnu testovaciu reláciu, ak pozná jej identifikátor. Preto je potrebné považovať toto nastavenie za dočasné.

Spätné volania akceptované bez kľúča API sa hlásia ako upozornenia v **logu testovacieho enginu** (raz pre každú testovaciu reláciu a volajúcu službu), čo umožňuje identifikovať služby, ktoré je ešte potrebné aktualizovať. Nie sú zahrnuté v logoch testovacích relácií.

#### Ako dokončiť prechod?

Keď všetky testovacie služby poskytnú svoj kľúč API, vypnite možnosť **Kľúče API sú voliteľné**, aby boli kľúče API vyžadované pre všetky spätné volania. Spätné volania testovacích služieb si môžete zobraziť a spravovať na [obrazovke správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternatívne môžete spätné volania spravovať prostredníctvom premenných prostredia nastavených na komponente `gitb-ui` takto:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Viac informácií o dostupných premenných prostredia nájdete v [sprievodcovi inštaláciou pre produkciu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
