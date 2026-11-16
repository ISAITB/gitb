Kasutajaliidese side **viibib**. See tähendab, et komponent `gitb-ui` suudab luua oma esiotsaga (mis töötab kasutaja brauseris)
serveri saadetavate sündmuste ühenduse, kuid selle saadetavaid sündmusi ei edastata kohe.

#### Milline on mõju?

Töötavate testsessioonide uuendused (nt testisammu edenemine või kasutaja sisendi päringud) jõuavad kasutajaliidesesse
hilinemisega või hoogudena. Kui teste täidetakse interaktiivselt kasutajaliidese kaudu, võivad need näida hangunud või
edenevat suurte viivitustega. Pange tähele, et teste on endiselt võimalik täita ilma sellele sidele tuginemata:
* Kasutajaliidese kaudu, valides testide käivitamise **taustal**.
* **REST API** kaudu (kui see on lubatud).

#### Kuidas seda lahendada?

See tuleneb tavaliselt **pöördvahendajast** (või muust võrgukomponendist), mis asub kasutajate ja komponendi `gitb-ui`
vahel ning puhverdab vastuseid. Peate Test Bedi teede jaoks vastuste puhverdamise keelama, näiteks:
* **nginx** puhul seadke `proxy_buffering off;` (Test Bed saadab ka vastuse päise `X-Accel-Buffering: no`, mis
  lülitab nginxi puhul puhverdamise vaikimisi välja, välja arvatud juhul, kui vahendaja on seadistatud seda ignoreerima direktiiviga `proxy_ignore_headers`).
* **Apache HTTP Serveri** puhul kasutage definitsioonis `ProxyPass` valikut `flushpackets=on`.
* **HAProxy** puhul ärge kasutage valikut `option http-buffer-request` ja veenduge, et `text/event-stream`
  vastustele ei rakendata pakkimist.
* **Kubernetese sissepääsukontrolleritel** rakendage samaväärsed annotatsioonid vahendaja puhverdamise keelamiseks.

Veenduge ka, et vahendaja rakendatav pakkimine (nt gzip) ei ole `text/event-stream` vastuste puhul lubatud.

Lisateavet leiate [tootmispaigalduse juhendist](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), eriti jaotisest
[pöördvahendaja seadistamine](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
