Spätné volania z [vlastných testovacích služieb](https://www.itb.ec.europa.eu/docs/services/latest/) sú **povolené**, ale bez požiadavky na predloženie platných **kľúčov API**. Takéto spätné volania sa uskutočňujú počas testovacích relácií na:

- Upozornenie testovacieho nástroja na dokončenie čakajúcich krokov `receive` (alebo krokov `interact` s obsluhou).
- Odoslanie správ na pridanie do **záznamu testovacej relácie**.

Aktuálna konfigurácia znamená, že:

- Spätné volania REST sú %s.
- Spätné volania SOAP sú %s.
- Testovacie služby nemusia na spätné volania predkladať platný kľúč API.

Vzhľadom na to, že bežíte v **produkčnom režime**, považuje sa to za potenciálnu zraniteľnosť, ktorú treba riešiť.

#### Aký je dopad?

Ak sú API spätných volaní testovacích služieb povolené, ale kľúče API sa nevyžadujú, externá služba by mohla odoslať upozornenie pre ľubovoľnú aktívnu testovaciu reláciu, ak pozná jej identifikátor. Okrem toho, aj keď konkrétne testovacie relácie nie sú dotknuté, testovací nástroj bude prichádzajúce požiadavky na svojich API spätných volaní spracúvať pred ich zamietnutím, čo vedie k zbytočnému využívaniu zdrojov.

#### Ako spravovať nastavenia spätných volaní?

Nastavenia spätných volaní testovacích služieb si môžete zobraziť a spravovať na [obrazovke správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Spätné volania môžete spravovať aj pomocou premenných prostredia komponentu `gitb-ui` takto:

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
  ...
```

Ďalšie informácie o dostupných premenných prostredia nájdete v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
